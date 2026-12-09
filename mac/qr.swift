// Dibuja un código QR en PNG con lo que ya trae macOS (sin instalar nada).
// Uso: swift qr.swift "texto" salida.png
import AppKit
import CoreImage

let args = CommandLine.arguments
guard args.count == 3, let datos = args[1].data(using: .utf8),
      let filtro = CIFilter(name: "CIQRCodeGenerator") else {
    FileHandle.standardError.write("Uso: swift qr.swift \"texto\" salida.png\n".data(using: .utf8)!); exit(1)
}
filtro.setValue(datos, forKey: "inputMessage")
filtro.setValue("M", forKey: "inputCorrectionLevel")
let img = filtro.outputImage!.transformed(by: CGAffineTransform(scaleX: 10, y: 10))
let rep = NSBitmapImageRep(ciImage: img)
try rep.representation(using: .png, properties: [:])!.write(to: URL(fileURLWithPath: args[2]))
