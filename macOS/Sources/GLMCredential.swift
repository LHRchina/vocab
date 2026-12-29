import Combine

@MainActor final class GLMCredential: ObservableObject {
    private let keychain: any GLMKeyStore
    private var loading = false
    @Published private var saved: String?
    @Published private(set) var loaded = false
    @Published private(set) var writing = false
    @Published private(set) var message: String?
    @Published var draft = ""
    @Published var remember = true
    @Published private(set) var replacing = false

    init(keychain: any GLMKeyStore = GLMKeychain.shared) { self.keychain = keychain }

    var hasSaved: Bool { saved != nil }
    var usingSaved: Bool { hasSaved && !replacing }
    var ready: Bool { loaded && !writing && (usingSaved || !draft.clean.isEmpty) }

    func load() async {
        guard !loaded, !loading else { return }
        loading = true
        defer { loading = false }
        do {
            saved = try await keychain.read()
        } catch {
            message = "无法读取钥匙串。可重试，或输入密钥仅用一次。"
            remember = false
        }
        loaded = true
    }

    func edit(_ enabled: Bool) {
        replacing = enabled
        remember = true
        draft = ""
        message = nil
    }

    func prepare(_ options: PodcastOptions) async -> PodcastOptions? {
        var request = options
        request.token = ""
        if request.useGLM {
            guard let token = await submit() else { return nil }
            request.token = token
        }
        return request
    }

    private func submit() async -> String? {
        guard ready else { return nil }
        if usingSaved { return saved }
        let token = draft.clean
        guard remember else { return token }
        writing = true
        defer { writing = false }
        do {
            try await keychain.save(token)
            saved = token
            edit(false)
            return token
        } catch {
            message = "保存失败。请重试，或取消勾选保存选项，仅用一次。"
            return nil
        }
    }

    func remove() async {
        guard !writing else { return }
        writing = true
        defer { writing = false }
        do {
            try await keychain.remove()
            saved = nil
            edit(false)
        } catch {
            message = "无法删除密钥，请检查钥匙串访问权限后重试。"
        }
    }

    func retry() async {
        loaded = false
        message = nil
        remember = true
        await load()
    }
}
