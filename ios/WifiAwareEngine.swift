import Foundation
import NitroModules

#if compiler(>=6.2) && canImport(WiFiAware) && canImport(DeviceDiscoveryUI) && os(iOS) && !targetEnvironment(macCatalyst)
import DeviceDiscoveryUI
import Network
import UIKit
import WiFiAware

func makeWifiAwareBackend() -> WifiAwareBackend? {
  if #available(iOS 26.0, *) { return WifiAwareEngine() }
  return nil
}

func isWifiAwareSupported() -> Bool {
  if #available(iOS 26.0, *) { return WACapabilities.supportedFeatures.contains(.wifiAware) }
  return false
}

/// Sessions are NetworkListener/NetworkBrowser runs and connections are
/// NetworkConnections; each lives as long as the Task that owns it.
@available(iOS 26.0, *)
private final class WifiAwareEngine: WifiAwareBackend, @unchecked Sendable {
  private final class Session: @unchecked Sendable {
    let id = UUID().uuidString
    let role: WifiAwareRole
    let performanceMode: WAPerformanceMode
    let emit: (WifiAwareEvent) -> Void
    var task: Task<Void, Never>?
    /// Subscriber: endpoints in range by paired device ID.
    var endpoints: [String: WAEndpoint] = [:]

    init(role: WifiAwareRole, performanceMode: WAPerformanceMode, emit: @escaping (WifiAwareEvent) -> Void) {
      self.role = role
      self.performanceMode = performanceMode
      self.emit = emit
    }

    func send(
      _ type: WifiAwareEventType,
      peerId: String? = nil,
      data: ArrayBuffer? = nil,
      alias: String? = nil,
      connectionId: String? = nil,
      clean: Bool? = nil,
      message: String? = nil
    ) {
      emit(WifiAwareEvent(
        type: type,
        sessionId: id,
        peerId: peerId,
        data: data,
        matchFilter: nil,
        distanceMeters: nil,
        pairable: nil,
        alias: alias,
        connectionId: connectionId,
        requestId: nil,
        bootstrappingMethod: nil,
        clean: clean,
        message: message.map { "munim-wifi: \($0)" }
      ))
    }
  }

  private final class Connection: @unchecked Sendable {
    let id = UUID().uuidString
    let session: Session
    let channel: NetworkConnection<TCP>
    let openedAt = Date()
    var peerId: String?
    /// Owns the receive loop; cancelling it closes the connection.
    var task: Task<Void, Never>?
    /// Tail of the send queue, so sends keep the order of the calls.
    var lastSend: Task<Void, Never>?

    init(session: Session, channel: NetworkConnection<TCP>, peerId: String?) {
      self.session = session
      self.channel = channel
      self.peerId = peerId
    }
  }

  private static let startTimeout: TimeInterval = 15
  private static let maximumChunk = 65_536

  private let lock = NSLock()
  private var sessions: [String: Session] = [:]
  private var connections: [String: Connection] = [:]

  private func locked<T>(_ body: () -> T) -> T {
    lock.lock()
    defer { lock.unlock() }
    return body()
  }

  // MARK: - Status

  private var isSupported: Bool { isWifiAwareSupported() }

  func status() async -> WifiAwareStatus {
    let supported = isSupported
    return WifiAwareStatus(
      supported: supported,
      available: supported,
      pairingSupported: supported,
      offloadedBootstrappingMethods: [],
      cipherSuites: [],
      instantCommunicationSupported: nil,
      maxServiceNameLength: nil,
      maxServiceInfoLength: nil,
      maxMatchFilterLength: nil,
      maxPublishSessions: supported ? Double(WACapabilities.maximumPublishableServices) : nil,
      maxSubscribeSessions: supported ? Double(WACapabilities.maximumSubscribableServices) : nil,
      maxConnections: supported ? Double(WACapabilities.maximumConnectableDevices) : nil,
      availablePublishSessions: nil,
      availableSubscribeSessions: nil,
      availableConnections: nil,
      declaredPublishServices: Self.declaredServices("Publishable"),
      declaredSubscribeServices: Self.declaredServices("Subscribable"),
      message: supported ? nil : "munim-wifi: this device has no Wi-Fi Aware support"
    )
  }

  /// Read from Info.plist rather than allServices, which needs the entitlement.
  private static func declaredServices(_ role: String) -> [String] {
    let services = Bundle.main.object(forInfoDictionaryKey: "WiFiAwareServices") as? [String: [String: Any]] ?? [:]
    return services.filter { $0.value[role] != nil }.map(\.key).sorted()
  }

  private static func undeclared(_ name: String, _ role: WifiAwareRole) -> WifiOperationOutcome {
    HybridMunimWifiAware.outcome(
      .failed,
      "\(name) is not declared as \(role == .publish ? "Publishable" : "Subscribable") under WiFiAwareServices in " +
        "Info.plist; add it to the config plugin option ios.wifiAware"
    )
  }

  /// `nil` means the service may be used.
  private func problem(with name: String, _ role: WifiAwareRole) -> WifiOperationOutcome? {
    guard isSupported else {
      return HybridMunimWifiAware.outcome(.unsupported, "this device has no Wi-Fi Aware support")
    }
    let declared = Self.declaredServices(role == .publish ? "Publishable" : "Subscribable")
    return declared.contains(name) ? nil : Self.undeclared(name, role)
  }

  private static func describe(_ error: Error) -> (WifiOperationStatus, String) {
    let aware = (error as? WAError) ?? (error as? NWError)?.wifiAware
    guard let aware else { return (.failed, error.localizedDescription) }
    switch aware {
    case .wifiAwareUnsupported:
      return (.unsupported, "this device has no Wi-Fi Aware support")
    case .entitlementMissing:
      return (.failed, "the app lacks the com.apple.developer.wifi-aware entitlement")
    case .noRadioResources:
      return (.unavailable, "no radio resources are free for Wi-Fi Aware right now")
    case .noPairedDevices:
      return (.unavailable, "no device is paired yet; call presentWifiAwarePairing() first")
    default:
      return (.failed, aware.localizedDescription)
    }
  }

  // MARK: - Sessions

  private func pairedDevices(matching ids: [String]) async throws -> [WAPairedDevice] {
    let all = try await WAPairedDevice.allDevices.current() ?? [:]
    return all.values.filter { ids.contains(String($0.id)) }
  }

  func startSession(
    _ options: NativeWifiAwareSessionOptions,
    emit: @escaping (WifiAwareEvent) -> Void
  ) async -> WifiOperationOutcome {
    if let problem = problem(with: options.serviceName, options.role) { return problem }
    let session = Session(
      role: options.role,
      performanceMode: options.performanceMode == .realtime ? .realtime : .bulk,
      emit: emit
    )
    let selected: [WAPairedDevice]?
    do {
      if let ids = options.pairedDeviceIds, !ids.isEmpty {
        let found = try await pairedDevices(matching: ids)
        guard !found.isEmpty else {
          return HybridMunimWifiAware.outcome(.unavailable, "none of pairedDeviceIds is paired with this app")
        }
        selected = found
      } else {
        selected = nil
      }
    } catch {
      let (status, message) = Self.describe(error)
      return HybridMunimWifiAware.outcome(status, message)
    }
    let duration = options.ttlSeconds.flatMap { $0 > 0 ? Duration.seconds($0) : nil }
    let started = StartGate()

    switch options.role {
    case .publish:
      guard let service = WAPublishableService.allServices[options.serviceName] else {
        return Self.undeclared(options.serviceName, .publish)
      }
      let provider = WAPublisherListener.wifiAware(
        .connecting(
          to: service,
          from: selected.map { .selected($0) } ?? .allPairedDevices,
          datapath: session.performanceMode == .realtime ? .realtime : .defaults
        ),
        active: duration
      )
      let listener: NetworkListener<TCP>
      do {
        listener = try NetworkListener(for: provider, using: Self.parameters(session.performanceMode))
      } catch {
        let (status, message) = Self.describe(error)
        return HybridMunimWifiAware.outcome(status, message)
      }
      listener.onStateUpdate { _, state in
        switch state {
        case .ready: started.open(nil)
        case .failed(let error): started.open(error)
        case .waiting(let error): started.note(error)
        default: break
        }
      }
      let accepts = options.acceptConnections == true
      locked { sessions[session.id] = session }
      session.task = Task { [weak self] in
        var failure: Error?
        do {
          try await listener.run { [weak self] channel in
            guard accepts, let self else { return }
            await self.serve(channel, of: session)
          }
        } catch {
          failure = error
        }
        started.open(failure ?? CancellationError())
        self?.finish(session, failure)
      }

    case .subscribe:
      guard let service = WASubscribableService.allServices[options.serviceName] else {
        return Self.undeclared(options.serviceName, .subscribe)
      }
      let provider = WASubscriberBrowser.wifiAware(
        .connecting(to: selected.map { .selected($0) } ?? .allPairedDevices, from: service),
        active: duration
      )
      let browser = NetworkBrowser(for: provider)
      browser.onStateUpdate { _, state in
        switch state {
        case .ready: started.open(nil)
        case .failed(let error): started.open(error)
        case .waiting(let error): started.note(error)
        default: break
        }
      }
      locked { sessions[session.id] = session }
      session.task = Task { [weak self] in
        var failure: Error?
        do {
          try await browser.run { [weak self] (endpoints: [WAEndpoint]) -> Void in
            // Peers reach JS only after startWifiAware...() resolved with the session.
            await started.wait()
            self?.update(session, endpoints)
          }
        } catch {
          failure = error
        }
        started.open(failure ?? CancellationError())
        self?.finish(session, failure)
      }
    }

    guard let error = await started.result(timeout: Self.startTimeout) else {
      return HybridMunimWifiAware.outcome(.success, id: session.id)
    }
    // Drop the session before cancelling so it does not report its end.
    locked { sessions[session.id] = nil }
    session.task?.cancel()
    if error is CancellationError {
      return HybridMunimWifiAware.outcome(.cancelled, "the session was stopped before it started")
    }
    let (status, message) = Self.describe(error)
    return HybridMunimWifiAware.outcome(status, message)
  }

  private static func parameters(_ mode: WAPerformanceMode) -> NWParametersBuilder<TCP> {
    .parameters { TCP().noDelay(mode == .realtime) }.wifiAware { $0.performanceMode = mode }
  }

  private func update(_ session: Session, _ endpoints: [WAEndpoint]) {
    var current: [String: WAEndpoint] = [:]
    for endpoint in endpoints { current[String(endpoint.device.id)] = endpoint }
    let previous = locked { () -> [String: WAEndpoint]? in
      guard sessions[session.id] != nil else { return nil }
      let old = session.endpoints
      session.endpoints = current
      return old
    }
    guard let previous else { return }
    for (id, endpoint) in current where previous[id] == nil {
      session.send(.peerfound, peerId: id, alias: endpoint.device.name ?? endpoint.device.pairingInfo?.pairingName)
    }
    for id in previous.keys where current[id] == nil {
      session.send(.peerlost, peerId: id)
    }
  }

  func stopSession(_ id: String) -> WifiOperationOutcome {
    guard let session = locked({ sessions[id] }) else { return Self.missingSession(id) }
    finish(session, nil)
    session.task?.cancel()
    return HybridMunimWifiAware.outcome(.success, id: id)
  }

  /// Reports the end of a session once and closes its connections.
  private func finish(_ session: Session, _ error: Error?) {
    let open = locked { () -> [Connection]? in
      guard sessions.removeValue(forKey: session.id) != nil else { return nil }
      return connections.values.filter { $0.session === session }
    }
    guard let open else { return }
    open.forEach { close($0, error: nil) }
    let message = error.flatMap { $0 is CancellationError ? nil : Self.describe($0).1 }
    session.send(.sessionended, message: message)
  }

  private static func missingSession(_ id: String) -> WifiOperationOutcome {
    HybridMunimWifiAware.outcome(.failed, "no Wi-Fi Aware session matches \"\(id)\"")
  }

  // MARK: - Connections

  /// Publisher: runs one accepted connection until it closes.
  private func serve(_ channel: NetworkConnection<TCP>, of session: Session) async {
    let device = try? await channel.currentPath?.wifiAware?.endpoint.device
    let connection = Connection(session: session, channel: channel, peerId: device.map { String($0.id) })
    let task = Task {
      session.send(.connectionopened, peerId: connection.peerId, connectionId: connection.id)
      await self.receive(connection)
    }
    connection.task = task
    let isOpen = locked { () -> Bool in
      guard sessions[session.id] != nil else { return false }
      connections[connection.id] = connection
      return true
    }
    guard isOpen else {
      task.cancel()
      return
    }
    await withTaskCancellationHandler {
      await task.value
    } onCancel: {
      task.cancel()
    }
  }

  private func receive(_ connection: Connection) async {
    do {
      while !Task.isCancelled {
        let message = try await connection.channel.receive(atMost: Self.maximumChunk)
        if !message.content.isEmpty, let buffer = try? ArrayBuffer.copy(data: message.content) {
          connection.session.send(
            .connectiondata,
            peerId: connection.peerId,
            data: buffer,
            connectionId: connection.id
          )
        }
        if message.metadata.endOfStream { break }
      }
      close(connection, error: nil)
    } catch {
      close(connection, error: Task.isCancelled || error is CancellationError ? nil : error)
    }
  }

  func connect(
    sessionId: String,
    peerId: String,
    options: WifiAwareConnectOptions
  ) async -> WifiAwareConnectionOutcome {
    func failed(_ status: WifiOperationStatus, _ message: String) -> WifiAwareConnectionOutcome {
      WifiAwareConnectionOutcome(
        status: status,
        connectionId: nil,
        peerAddress: nil,
        peerPort: nil,
        message: "munim-wifi: \(message)"
      )
    }
    guard let session = locked({ sessions[sessionId] }) else {
      return failed(.failed, "no Wi-Fi Aware session matches \"\(sessionId)\"")
    }
    guard session.role == .subscribe else {
      return failed(.failed, "an iOS publisher cannot dial; set acceptConnections and wait for connectionOpened")
    }
    guard let endpoint = locked({ session.endpoints[peerId] }) else {
      return failed(.failed, "peer \"\(peerId)\" is not in range")
    }
    let mode = options.performanceMode.map { $0 == .realtime ? WAPerformanceMode.realtime : .bulk }
      ?? session.performanceMode
    let channel = NetworkConnection(to: endpoint, using: Self.parameters(mode))
    let connection = Connection(session: session, channel: channel, peerId: peerId)
    let started = StartGate()
    channel.onStateUpdate { _, state in
      switch state {
      case .ready: started.open(nil)
      case .failed(let error): started.open(error)
      case .waiting(let error): started.note(error)
      case .cancelled: started.open(CancellationError())
      default: break
      }
    }
    // Receiving is what starts a NetworkConnection.
    let first = Task { try await channel.receive(atMost: Self.maximumChunk) }
    if let error = await started.result(timeout: (options.timeout ?? 30_000) / 1_000) {
      first.cancel()
      let (status, message) = Self.describe(error)
      return failed(status, error is CancellationError ? "the connection was cancelled" : message)
    }
    let isOpen = locked { () -> Bool in
      guard sessions[sessionId] != nil else { return false }
      connections[connection.id] = connection
      return true
    }
    guard isOpen else {
      first.cancel()
      return failed(.cancelled, "the session ended")
    }
    connection.task = Task {
      session.send(.connectionopened, peerId: peerId, connectionId: connection.id)
      await withTaskCancellationHandler {
        await self.continueReceiving(connection, first)
      } onCancel: {
        first.cancel()
      }
    }
    let (address, port) = Self.address(of: channel.remoteEndpoint)
    return WifiAwareConnectionOutcome(
      status: .success,
      connectionId: connection.id,
      peerAddress: address,
      peerPort: port,
      message: nil
    )
  }

  /// Delivers the chunk that opened the connection, then keeps reading.
  private func continueReceiving(
    _ connection: Connection,
    _ first: Task<TCP.Message<Data>, Error>
  ) async {
    do {
      let message = try await first.value
      if !message.content.isEmpty, let buffer = try? ArrayBuffer.copy(data: message.content) {
        connection.session.send(
          .connectiondata,
          peerId: connection.peerId,
          data: buffer,
          connectionId: connection.id
        )
      }
      if message.metadata.endOfStream {
        close(connection, error: nil)
      } else {
        await receive(connection)
      }
    } catch {
      close(connection, error: Task.isCancelled || error is CancellationError ? nil : error)
    }
  }

  private static func address(of endpoint: NWEndpoint?) -> (String?, Double?) {
    guard case .hostPort(let host, let port)? = endpoint else { return (nil, nil) }
    return ("\(host)", Double(port.rawValue))
  }

  func send(connectionId: String, data: Data) -> Promise<WifiOperationOutcome> {
    let promise = Promise<WifiOperationOutcome>()
    let queued = locked { () -> Bool in
      guard let connection = connections[connectionId] else { return false }
      let previous = connection.lastSend
      connection.lastSend = Task {
        await previous?.value
        do {
          try await connection.channel.send(data)
          promise.resolve(withResult: HybridMunimWifiAware.outcome(.success, id: connectionId))
        } catch {
          promise.resolve(withResult: HybridMunimWifiAware.outcome(
            .failed,
            "sending failed: \(Self.describe(error).1)"
          ))
        }
      }
      return true
    }
    if !queued { promise.resolve(withResult: Self.missingConnection(connectionId)) }
    return promise
  }

  func closeConnection(_ id: String) -> WifiOperationOutcome {
    guard let connection = locked({ connections[id] }) else { return Self.missingConnection(id) }
    close(connection, error: nil)
    return HybridMunimWifiAware.outcome(.success, id: id)
  }

  private static func missingConnection(_ id: String) -> WifiOperationOutcome {
    HybridMunimWifiAware.outcome(.failed, "no open Wi-Fi Aware connection matches \"\(id)\"")
  }

  private func close(_ connection: Connection, error: Error?) {
    guard locked({ connections.removeValue(forKey: connection.id) }) != nil else { return }
    connection.task?.cancel()
    connection.session.send(
      .connectionclosed,
      peerId: connection.peerId,
      connectionId: connection.id,
      clean: error == nil,
      message: error.map { Self.describe($0).1 }
    )
  }

  func connectionInfo(_ id: String) async -> WifiAwareConnectionInfo? {
    guard let connection = locked({ connections[id] }) else { return nil }
    let path = connection.channel.currentPath
    let performance = (try? await path?.wifiAware)?.performance
    let latency = performance?.transmitLatency[.bestEffort]?.average
    let (address, port) = Self.address(of: connection.channel.remoteEndpoint)
    return WifiAwareConnectionInfo(
      connectionId: id,
      peerId: connection.peerId,
      peerAddress: address,
      peerPort: port,
      interfaceName: path?.availableInterfaces.first?.name,
      frequenciesMhz: nil,
      bandwidthMhz: nil,
      signalStrength: performance?.signalStrength,
      throughputCeilingMbps: performance?.throughputCeiling,
      throughputCapacityMbps: performance?.throughputCapacity,
      transmitLatencyMs: latency.map { $0 / .milliseconds(1) },
      activeSeconds: Date().timeIntervalSince(connection.openedAt)
    )
  }

  // MARK: - Pairing

  func pairedDevices() async throws -> [WifiAwarePairedDevice] {
    guard isSupported else { return [] }
    let devices = try await WAPairedDevice.allDevices.current() ?? [:]
    return devices.values.sorted { $0.id < $1.id }.map { device in
      WifiAwarePairedDevice(
        id: String(device.id),
        name: device.name,
        pairingName: device.pairingInfo?.pairingName,
        vendorName: device.pairingInfo?.vendorName,
        modelName: device.pairingInfo?.modelName
      )
    }
  }

  func presentPairing(serviceName: String, role: WifiAwareRole) async -> WifiOperationOutcome {
    if let problem = problem(with: serviceName, role) { return problem }
    let before: Set<UInt64>
    do {
      before = Set((try await WAPairedDevice.allDevices.current() ?? [:]).keys)
    } catch {
      let (status, message) = Self.describe(error)
      return HybridMunimWifiAware.outcome(status, message)
    }
    if let problem = await Self.runPairingUI(serviceName: serviceName, role: role) { return problem }
    let after = Set(((try? await WAPairedDevice.allDevices.current()) ?? [:]).keys)
    guard let added = after.subtracting(before).first else {
      return HybridMunimWifiAware.outcome(.cancelled, "no new device was paired")
    }
    return HybridMunimWifiAware.outcome(.success, id: String(added))
  }

  /// Shows the system UI and returns when it is gone; non-nil when it cannot be shown.
  @MainActor
  private static func runPairingUI(serviceName: String, role: WifiAwareRole) async -> WifiOperationOutcome? {
    guard let presenter = topViewController() else {
      return HybridMunimWifiAware.outcome(.failed, "there is no window to show the pairing screen in")
    }
    let unavailable = HybridMunimWifiAware.outcome(.unsupported, "the system pairing screen is unavailable on this device")
    let controller: UIViewController
    switch role {
    case .publish:
      guard let service = WAPublishableService.allServices[serviceName] else { return undeclared(serviceName, role) }
      let provider = WAPublisherListener.wifiAware(.connecting(to: service, from: .userSpecifiedDevices))
      guard DDDevicePairingViewController.isSupported(provider) else { return unavailable }
      controller = DDDevicePairingViewController(listenerProvider: provider, access: .default)
    case .subscribe:
      guard let service = WASubscribableService.allServices[serviceName] else { return undeclared(serviceName, role) }
      let provider = WASubscriberBrowser.wifiAware(.connecting(to: .userSpecifiedDevices, from: service))
      let descriptor = provider.makeDescriptor()
      let parameters = provider.configureParameters(.tcp)
      guard
        DDDevicePickerViewController.isSupported(descriptor, using: parameters),
        let picker = DDDevicePickerViewController(browseDescriptor: descriptor, parameters: parameters, access: .default)
      else { return unavailable }
      controller = picker
    }
    presenter.present(controller, animated: true)
    // Neither controller reports being closed, so watch for it.
    repeat {
      try? await Task.sleep(for: .milliseconds(300))
    } while controller.presentingViewController != nil
    return nil
  }

  @MainActor
  private static func topViewController() -> UIViewController? {
    let windows = UIApplication.shared.connectedScenes
      .compactMap { $0 as? UIWindowScene }
      .filter { $0.activationState == .foregroundActive }
      .flatMap(\.windows)
    var top = (windows.first(where: \.isKeyWindow) ?? windows.first)?.rootViewController
    while let presented = top?.presentedViewController, !presented.isBeingDismissed { top = presented }
    return top
  }
}

/// Turns state callbacks into one awaitable result: nil once ready, or the
/// error that ended the attempt.
@available(iOS 26.0, *)
private final class StartGate: @unchecked Sendable {
  private struct TimedOut: LocalizedError {
    let reason: String?
    var errorDescription: String? { reason.map { "timed out while waiting: \($0)" } ?? "timed out" }
  }

  private let lock = NSLock()
  private var outcome: Error??
  private var waiters: [CheckedContinuation<Error?, Never>] = []
  private var lastNote: Error?

  /// Settles the gate; later calls are ignored.
  func open(_ error: Error?) {
    lock.lock()
    guard outcome == nil else {
      lock.unlock()
      return
    }
    outcome = .some(error)
    let waiting = waiters
    waiters = []
    lock.unlock()
    waiting.forEach { $0.resume(returning: error) }
  }

  /// Remembers why the system is waiting, for the timeout message.
  func note(_ error: Error) {
    lock.lock()
    lastNote = error
    lock.unlock()
  }

  func result(timeout: TimeInterval) async -> Error? {
    let timer = Task { [weak self] in
      try? await Task.sleep(for: .seconds(timeout))
      guard !Task.isCancelled, let self else { return }
      self.open(self.timeoutError())
    }
    defer { timer.cancel() }
    return await settled()
  }

  func wait() async { _ = await settled() }

  private func timeoutError() -> Error {
    lock.lock()
    defer { lock.unlock() }
    // A Wi-Fi Aware reason (such as no paired devices) says more than the timeout.
    if let nwError = lastNote as? NWError, nwError.wifiAware != nil { return nwError }
    return TimedOut(reason: lastNote?.localizedDescription)
  }

  private func settled() async -> Error? {
    await withCheckedContinuation { continuation in
      lock.lock()
      if case .some(let error) = outcome {
        lock.unlock()
        continuation.resume(returning: error)
      } else {
        waiters.append(continuation)
        lock.unlock()
      }
    }
  }
}
#else
func makeWifiAwareBackend() -> WifiAwareBackend? { nil }
func isWifiAwareSupported() -> Bool { false }
#endif
