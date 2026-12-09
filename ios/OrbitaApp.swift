import AVFoundation
import CoreImage.CIFilterBuiltins
import OrbitaShared
import PhotosUI
import SwiftUI
import Vision
import VisionKit

struct ExhibitCard: Decodable {
    let id: String
    let title: String
    let description: String
    let color: String

    static let offline = {
        let exhibit = OfflineCatalog.shared.starter
        return ExhibitCard(id: exhibit.id, title: exhibit.title, description: exhibit.description_, color: exhibit.color)
    }()
}

struct Selection: Decodable {
    let version: Int
}

struct ServiceFailure: Error {
    let status: Int
}

final class RejectRedirect: NSObject, URLSessionTaskDelegate {
    func urlSession(_ session: URLSession, task: URLSessionTask, willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest, completionHandler: @escaping (URLRequest?) -> Void) {
        completionHandler(nil)
    }
}

struct Exchange {
    let endpoint: String
    let token: String

    func request<Value: Decodable>(_ route: String, body: Data? = nil) async throws -> Value {
        guard let base = URL(string: endpoint), let host = base.host, base.user == nil, base.query == nil,
              base.fragment == nil, base.scheme == "https" ||
              (base.scheme == "http" && (host == "127.0.0.1" || host == "localhost")) else {
            throw URLError(.badURL)
        }
        var request = URLRequest(url: base.appending(path: route), timeoutInterval: 4)
        request.setValue("Bearer " + token, forHTTPHeaderField: "Authorization")
        if let body {
            request.httpMethod = "PUT"
            request.httpBody = body
            request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        }
        let (data, response) = try await URLSession.shared.data(for: request, delegate: RejectRedirect())
        guard let status = (response as? HTTPURLResponse)?.statusCode else { throw URLError(.badServerResponse) }
        guard (200..<300).contains(status) else { throw ServiceFailure(status: status) }
        return try JSONDecoder().decode(Value.self, from: data)
    }

    func publish(id: String) async throws -> Selection {
        struct Publication: Encodable {
            let id: String
            let version: Int
            let key: String
        }
        let selection: Selection = try await request("v1/selection")
        let body = try JSONEncoder().encode(Publication(id: id, version: selection.version, key: UUID().uuidString))
        do {
            return try await request("v1/selection", body: body)
        } catch is URLError where !Task.isCancelled {
            return try await request("v1/selection", body: body)
        }
    }
}

@main
struct OrbitaApp: App {
    var body: some Scene { WindowGroup { HomeScreen() } }
}

struct HomeScreen: View {
    @AppStorage("endpoint") private var endpoint = "http://127.0.0.1:8080"
    @AppStorage("token") private var token = ""
    @State private var exhibit = ExhibitCard.offline
    @State private var status = "Ficha solar disponible sin conexión."
    @State private var filtered = false
    @State private var publishing = false
    @State private var code = ""
    @State private var image: PhotosPickerItem?
    @State private var sheet: Sheet?
    @State private var retry: (() -> Void)?
    @State private var operation = Task<Void, Never> {}

    private enum Sheet: String, Identifiable {
        case code, qr, connection, scanner, scene
        var id: String { rawValue }
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 13) {
                Text("Órbita QR").font(.largeTitle.bold())
                Text("Explora y comparte una ficha del espacio.").foregroundStyle(.secondary)
                VStack(alignment: .leading, spacing: 8) {
                    Text(exhibit.title).font(.title.bold())
                    Text(exhibit.description)
                    Button("Alternar filtro frío") { filtered.toggle() }
                        .buttonStyle(.bordered).tint(.black)
                }
                .foregroundStyle(.black)
                .padding(18).frame(maxWidth: .infinity, alignment: .leading)
                .background(filtered ? Color(hex: "#BFD7FF") : Color(hex: exhibit.color),
                            in: RoundedRectangle(cornerRadius: 20))
                Text(status).font(.callout).accessibilityAddTraits(.updatesFrequently)
                if let retry { action("Reintentar", retry) }
                action("Generar QR de esta ficha") { sheet = .qr }
                action("Escanear QR con cámara", openScanner)
                PhotosPicker(selection: $image, matching: .images) {
                    Text("Leer QR desde imagen").frame(maxWidth: .infinity)
                }.buttonStyle(.bordered)
                action("Ingresar código de ficha") { sheet = .code }
                action("Abrir realidad aumentada") { sheet = .scene }
                action("Enviar ficha a Android TV", publish).disabled(publishing)
                action("Configurar conexión") { sheet = .connection }
            }
            .padding(22)
        }
        .background(Color(hex: "#101722").ignoresSafeArea())
        .preferredColorScheme(.dark)
        .tint(Color(hex: "#FFD498"))
        .onChange(of: image) { _, item in
            guard let item else { return }
            begin("Leyendo imagen…") {
                guard let data = try await item.loadTransferable(type: Data.self) else { return }
                var request = DetectBarcodesRequest()
                request.symbologies = [.qr]
                let codes = try await request.perform(on: data)
                guard !Task.isCancelled else { return }
                image = nil
                if let payload = codes.first?.payloadString { select(payload) }
                else { status = "No se encontró un QR legible en la imagen." }
            }
        }
        .sheet(item: $sheet) { current in
            NavigationStack {
                Group {
                    switch current {
                    case .code:
                        Form {
                            TextField("p10:v1:lunar", text: $code).textInputAutocapitalization(.never).autocorrectionDisabled()
                            Button("Consultar") { sheet = nil; select(code) }
                        }.navigationTitle("Código de ficha")
                    case .qr:
                        VStack(spacing: 16) {
                            let payload = ContentContract.shared.encodeQr(id: exhibit.id)
                            if let bitmap = makeQr(payload) {
                                Image(uiImage: bitmap).interpolation(.none).resizable()
                                    .frame(width: 230, height: 230)
                                    .padding(12).background(.white)
                                    .accessibilityLabel("QR de \(exhibit.title)")
                            }
                            Text(payload).monospaced()
                        }.navigationTitle(exhibit.title)
                    case .connection:
                        Form {
                            TextField("Endpoint", text: $endpoint).keyboardType(.URL)
                                .textInputAutocapitalization(.never).autocorrectionDisabled()
                            SecureField("Token de presentador", text: $token)
                        }.navigationTitle("Conexión")
                    case .scene:
                        ArScreen(color: UIColor(Color(hex: filtered ? "#BFD7FF" : exhibit.color)))
                    case .scanner:
                        QrScanner { payload in sheet = nil; select(payload) }
                            .ignoresSafeArea().navigationTitle("Escanear QR")
                    }
                }
                .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Cerrar") { sheet = nil } } }
            }
            .preferredColorScheme(.dark)
        }
    }

    private func action(_ label: String, _ run: @escaping () -> Void) -> some View {
        Button(action: run) { Text(label).frame(maxWidth: .infinity) }.buttonStyle(.bordered)
    }

    private func openScanner() {
        guard DataScannerViewController.isSupported else {
            status = "Cámara de QR no disponible. Usa una imagen o ingresa el código."
            return
        }
        Task {
            let granted = await AVCaptureDevice.requestAccess(for: .video)
            if granted && DataScannerViewController.isAvailable { sheet = .scanner }
            else { status = "Cámara no disponible. Usa una imagen o revisa el permiso en Ajustes." }
        }
    }

    private func select(_ payload: String) {
        guard let id = ContentContract.shared.parseQr(payload: payload) else {
            operation.cancel()
            status = "QR inválido. Usa un código de Órbita QR versión 1."
            retry = nil
            return
        }
        begin("Consultando ficha…", retrying: { select(payload) }) {
            do {
                let result: ExhibitCard = try await Exchange(endpoint: endpoint, token: token).request("v1/exhibits/" + id)
                guard !Task.isCancelled else { return }
                exhibit = result
                status = "Ficha consultada en el servicio."
            } catch let error where id == ExhibitCard.offline.id && !(error is ServiceFailure) {
                guard !Task.isCancelled else { return }
                exhibit = .offline
                status = "Sin conexión. Mostrando ficha solar local."
                retry = { select(payload) }
            }
        }
    }

    private func publish() {
        guard !publishing else { return }
        publishing = true
        let id = exhibit.id
        begin("Enviando ficha…", retrying: publish) {
            defer { publishing = false }
            guard !Task.isCancelled else { return }
            let result = try await Exchange(endpoint: endpoint, token: token).publish(id: id)
            guard !Task.isCancelled else { return }
            status = "Ficha enviada a la TV. Versión \(result.version)."
        }
    }

    private func begin(_ label: String, retrying: (() -> Void)? = nil, task: @escaping () async throws -> Void) {
        operation.cancel()
        status = label
        retry = nil
        operation = Task {
            do { try await task() }
            catch {
                guard !Task.isCancelled else { return }
                switch (error as? ServiceFailure)?.status {
                case 401, 403: status = "Cuenta sin autorización. Revisa el token."
                case 404: status = "La ficha solicitada no existe."
                case 409: status = "La selección cambió. Reintenta para actualizar."
                default: status = "No se pudo completar la operación. Revisa la conexión o la imagen."
                }
                retry = retrying
            }
        }
    }
}

struct QrScanner: UIViewControllerRepresentable {
    let onCode: (String) -> Void

    func makeCoordinator() -> Coordinator { Coordinator(onCode: onCode) }
    func makeUIViewController(context: Context) -> DataScannerViewController {
        let scanner = DataScannerViewController(recognizedDataTypes: [.barcode(symbologies: [.qr])],
                                                qualityLevel: .balanced, recognizesMultipleItems: false)
        scanner.delegate = context.coordinator
        try? scanner.startScanning()
        return scanner
    }
    func updateUIViewController(_ controller: DataScannerViewController, context: Context) {}
    static func dismantleUIViewController(_ controller: DataScannerViewController, coordinator: Coordinator) {
        controller.stopScanning()
    }

    final class Coordinator: NSObject, DataScannerViewControllerDelegate {
        let onCode: (String) -> Void
        private var consumed = false
        init(onCode: @escaping (String) -> Void) { self.onCode = onCode }
        func dataScanner(_ scanner: DataScannerViewController, didAdd addedItems: [RecognizedItem],
                         allItems: [RecognizedItem]) {
            guard !consumed, case .barcode(let barcode)? = addedItems.first,
                  let payload = barcode.payloadStringValue else { return }
            consumed = true
            scanner.stopScanning()
            onCode(payload)
        }
    }
}

private func makeQr(_ payload: String) -> UIImage? {
    let filter = CIFilter.qrCodeGenerator()
    filter.message = Data(payload.utf8)
    guard let output = filter.outputImage, let bitmap = CIContext().createCGImage(output, from: output.extent) else {
        return nil
    }
    return UIImage(cgImage: bitmap)
}

extension Color {
    init(hex: String) {
        let value = UInt32(hex.trimmingCharacters(in: CharacterSet(charactersIn: "#")), radix: 16) ?? 0xF5AF63
        self.init(red: Double((value >> 16) & 255) / 255, green: Double((value >> 8) & 255) / 255,
                  blue: Double(value & 255) / 255)
    }
}
