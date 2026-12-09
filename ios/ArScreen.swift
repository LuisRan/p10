import ARKit
import AVFoundation
import SceneKit
import SwiftUI
import os

struct ArScreen: View {
    let color: UIColor
    @Environment(\.scenePhase) private var phase
    @State private var running = false
    @State private var canRotate = false
    @State private var rotation = 0
    @State private var status = "Comprueba compatibilidad para abrir la cámara."

    var body: some View {
        ZStack(alignment: .bottom) {
            Color(hex: "#101722").ignoresSafeArea()
            if running {
                SatelliteView(color: color, rotation: rotation) { label, placed in
                    guard running else { return }
                    status = label
                    canRotate = placed
                }.ignoresSafeArea()
            }
            VStack(alignment: .leading, spacing: 12) {
                Text(status).accessibilityAddTraits(.updatesFrequently)
                if running {
                    Button("Girar satélite") { rotation += 1 }.disabled(!canRotate)
                    Button("Pausar cámara") { stop("Sesión en pausa. Puedes comenzar de nuevo.") }
                } else {
                    Button("Iniciar RA", action: open)
                }
            }
            .buttonStyle(.bordered)
            .padding(20)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(.ultraThinMaterial)
        }
        .navigationTitle("Realidad aumentada")
        .task(id: running) {
            guard running else { return }
            do {
                try await Task.sleep(for: .seconds(90))
                stop("Sesión pausada tras 90 segundos. Puedes comenzar de nuevo.")
            } catch {}
        }
        .onChange(of: phase) { _, newPhase in
            if running && newPhase != .active { stop("Sesión en pausa. Puedes comenzar de nuevo.") }
        }
    }

    private func open() {
        guard ARWorldTrackingConfiguration.isSupported else {
            status = "Este dispositivo no admite ARKit. Puedes volver a la ficha y compartirla."
            return
        }
        Task {
            if await AVCaptureDevice.requestAccess(for: .video) {
                status = "Escaneando. Mueve el iPhone lentamente sobre una mesa."
                running = true
            } else {
                status = "Permiso de cámara rechazado. Habilítalo en Ajustes o vuelve a la ficha."
            }
        }
    }

    private func stop(_ message: String) {
        running = false
        canRotate = false
        status = message
    }
}

private struct SatelliteView: UIViewRepresentable {
    let color: UIColor
    let rotation: Int
    let update: (String, Bool) -> Void

    func makeCoordinator() -> Coordinator { Coordinator(color: color, update: update) }
    func makeUIView(context: Context) -> ARSCNView {
        let view = ARSCNView(frame: .zero)
        view.automaticallyUpdatesLighting = true
        view.scene = SCNScene()
        view.delegate = context.coordinator
        view.session.delegate = context.coordinator
        view.session.delegateQueue = .main
        context.coordinator.view = view
        view.addGestureRecognizer(UITapGestureRecognizer(
            target: context.coordinator, action: #selector(Coordinator.place(_:))))
        let configuration = ARWorldTrackingConfiguration()
        configuration.planeDetection = [.horizontal]
        view.session.run(configuration)
        return view
    }

    func updateUIView(_ view: ARSCNView, context: Context) {
        let coordinator = context.coordinator
        if coordinator.lastRotation != rotation {
            coordinator.lastRotation = rotation
            coordinator.satellite?.runAction(.rotateBy(x: 0, y: .pi / 6, z: 0, duration: 0.2))
        }
    }

    static func dismantleUIView(_ view: ARSCNView, coordinator: Coordinator) {
        view.session.pause()
        view.session.delegate = nil
        view.delegate = nil
        if coordinator.frames > 1 {
            let duration = CACurrentMediaTime() - coordinator.start
            Logger(subsystem: "mx.p10.ios", category: "AR").info(
                "Duration: \(duration, privacy: .public)s; frames: \(coordinator.frames, privacy: .public); fps: \(Double(coordinator.frames) / duration, privacy: .public)"
            )
        }
    }

    final class Coordinator: NSObject, ARSessionDelegate, ARSCNViewDelegate {
        weak var view: ARSCNView?
        var lastRotation = 0
        var satellite: SCNNode?
        let start = CACurrentMediaTime()
        var frames = 0
        private let color: UIColor
        private let update: (String, Bool) -> Void
        private var placement: ARAnchor?
        private var planes = Set<UUID>()
        private var wasTracking = false
        private var tracking = false
        private var recoveredAt: CFTimeInterval = 0
        private var previous = ""

        init(color: UIColor, update: @escaping (String, Bool) -> Void) {
            self.color = color
            self.update = update
        }

        @objc func place(_ gesture: UITapGestureRecognizer) {
            guard tracking, let view,
                  let query = view.raycastQuery(from: gesture.location(in: view), allowing: .existingPlaneGeometry,
                                               alignment: .horizontal),
                  let result = view.session.raycast(query).first else { return }
            if let placement { view.session.remove(anchor: placement) }
            let anchor = ARAnchor(name: "satellite", transform: result.worldTransform)
            placement = anchor
            satellite = nil
            view.session.add(anchor: anchor)
        }

        func renderer(_ renderer: any SCNSceneRenderer, didAdd node: SCNNode, for anchor: ARAnchor) {
            guard anchor.name == "satellite" else { return }
            DispatchQueue.main.async { [weak self] in
                guard let self, placement?.identifier == anchor.identifier else { return }
                let model = SCNNode()
                model.addChildNode(box(color, 0, 0.10, 0.18, 0.15, 0.15))
                model.addChildNode(box(.systemBlue, -0.19, 0.10, 0.20, 0.024, 0.12))
                model.addChildNode(box(.systemBlue, 0.19, 0.10, 0.20, 0.024, 0.12))
                model.addChildNode(box(.lightGray, 0, 0.21, 0.025, 0.10, 0.025))
                node.addChildNode(model)
                satellite = model
            }
        }

        func session(_ session: ARSession, didAdd anchors: [ARAnchor]) {
            for anchor in anchors {
                if let plane = anchor as? ARPlaneAnchor { planes.insert(plane.identifier) }
            }
        }

        func session(_ session: ARSession, didRemove anchors: [ARAnchor]) {
            for anchor in anchors { planes.remove(anchor.identifier) }
        }

        func session(_ session: ARSession, didUpdate frame: ARFrame) {
            frames += 1
            switch frame.camera.trackingState {
            case .normal:
                if wasTracking && !tracking { recoveredAt = CACurrentMediaTime() }
                tracking = true
                wasTracking = true
                if recoveredAt > 0 && CACurrentMediaTime() - recoveredAt < 1.8 {
                    show("Seguimiento recuperado.")
                } else if satellite != nil {
                    show("Satélite anclado. Gíralo o toca otro punto del plano.")
                } else if !planes.isEmpty {
                    show("Superficie detectada. Toca el plano para anclar el satélite.")
                } else {
                    show("Escaneando. Mueve el iPhone lentamente sobre una mesa.")
                }
            default:
                tracking = false
                show(wasTracking ? "Seguimiento perdido. Enfoca una superficie iluminada." : "Escaneando…")
            }
        }

        func sessionWasInterrupted(_ session: ARSession) {
            tracking = false
            show("Seguimiento interrumpido. Vuelve a enfocar la superficie.")
        }

        func session(_ session: ARSession, didFailWithError error: any Error) {
            tracking = false
            show("No se pudo continuar con la cámara RA. Pausa y vuelve a iniciar.")
        }

        private func show(_ label: String) {
            guard label != previous else { return }
            previous = label
            update(label, tracking && satellite != nil)
        }

        private func box(_ color: UIColor, _ x: Float, _ y: Float, _ width: CGFloat,
                         _ height: CGFloat, _ depth: CGFloat) -> SCNNode {
            let geometry = SCNBox(width: width, height: height, length: depth, chamferRadius: 0.003)
            geometry.firstMaterial?.diffuse.contents = color
            let node = SCNNode(geometry: geometry)
            node.position = SCNVector3(x, y, 0)
            return node
        }
    }
}
