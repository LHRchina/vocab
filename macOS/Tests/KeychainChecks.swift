import Foundation

// Only ever inspect the randomly named test item. Run twice to check persistence.
@main struct KeychainChecks {
    static func main() async throws {
        if CommandLine.arguments.count == 1 {
            let id = UUID().uuidString
            for mode in ["write", "read"] {
                let check = Process()
                check.executableURL = Bundle.main.executableURL!
                check.arguments = [id, mode]
                try check.run()
                check.waitUntilExit()
                if check.terminationStatus != 0 { exit(1) }
            }
            return
        }
        guard CommandLine.arguments.count == 3, let id = UUID(uuidString: CommandLine.arguments[1]) else { exit(2) }
        let keys = GLMKeychain(service: "com.picwords.vocabulary.mac.checks." + id.uuidString)
        do {
            if CommandLine.arguments[2] == "write" {
                let missing = try await keys.read()
                precondition(missing == nil)
                try await keys.save("dummy-first")
                try await keys.save("dummy-second")
                print("Added and updated test key")
            } else {
                let saved = try await keys.read()
                try await keys.remove()
                precondition(saved == "dummy-second")
                let missing = try await keys.read()
                precondition(missing == nil)
                try await keys.remove()
                print("Reopened, read and removed test key")
            }
        } catch {
            try? await keys.remove()
            print("Keychain check failed", error)
            exit(1)
        }
    }
}
