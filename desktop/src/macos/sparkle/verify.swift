import CryptoKit
import Foundation

let arguments = CommandLine.arguments
guard arguments.count == 4,
      let publicKey = Data(base64Encoded: arguments[1]),
      let signature = Data(base64Encoded: arguments[2]),
      let key = try? Curve25519.Signing.PublicKey(rawRepresentation: publicKey),
      let file = try? Data(contentsOf: URL(fileURLWithPath: arguments[3])),
      key.isValidSignature(signature, for: file)
else {
    FileHandle.standardError.write(Data("The update is not signed with the key in the app\n".utf8))
    exit(1)
}
