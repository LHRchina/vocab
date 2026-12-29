import Foundation
import Security

protocol GLMKeyStore: Sendable {
    func read() async throws -> String?
    func save(_ token: String) async throws
    func remove() async throws
}

// Keep potentially blocking login-keychain calls off the UI thread.
actor GLMKeychain: GLMKeyStore {
    static let shared = GLMKeychain(service: "com.picwords.vocabulary.mac.glm")
    static let coding = GLMKeychain(service: "com.picwords.vocabulary.mac.glm.coding")
    private let service: String

    init(service: String) { self.service = service }

    private var query: [String: Any] {
        [kSecClass as String: kSecClassGenericPassword,
         kSecAttrService as String: service,
         kSecAttrAccount as String: "open.bigmodel.cn",
         kSecAttrSynchronizable as String: false]
    }

    struct Failure: Error {
        let status: OSStatus
    }

    func read() throws -> String? {
        var request = query
        request[kSecReturnData as String] = true
        request[kSecMatchLimit as String] = kSecMatchLimitOne
        var result: CFTypeRef?
        let status = SecItemCopyMatching(request as CFDictionary, &result)
        if status == errSecItemNotFound { return nil }
        guard status == errSecSuccess else { throw Failure(status: status) }
        guard let data = result as? Data, let token = String(data: data, encoding: .utf8), !token.isEmpty
        else { throw Failure(status: errSecDecode) }
        return token
    }

    func save(_ token: String) throws {
        guard !token.isEmpty else { throw Failure(status: errSecParam) }
        let value = [kSecValueData as String: Data(token.utf8)]
        var item = query
        item[kSecAttrLabel as String] = service.hasSuffix(".coding") ? "Vocabulary · Coding Plan" : "Vocabulary · 智谱 API Key"
        item.merge(value) { _, new in new }
        var status = SecItemAdd(item as CFDictionary, nil)
        if status == errSecDuplicateItem {
            status = SecItemUpdate(query as CFDictionary, value as CFDictionary)
        }
        guard status == errSecSuccess else { throw Failure(status: status) }
    }

    func remove() throws {
        let status = SecItemDelete(query as CFDictionary)
        guard status == errSecSuccess || status == errSecItemNotFound else { throw Failure(status: status) }
    }
}
