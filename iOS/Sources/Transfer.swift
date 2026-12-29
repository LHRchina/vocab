import Foundation
import CryptoKit
import Security

struct Pairing {
    let host: String
    let url: URL
    let pin: String
    let token: String
    init?(_ text: String) {
        guard let m = text.clean.wholeMatch(of: /picwords:\/\/sync\/([0-9.]+)\/([1-9][0-9]{3,4})\/([a-f0-9]{64})\/([a-f0-9]{48})/),
              let port = Int(m.2), (1024...65535).contains(port) else { return nil }
        let ip = m.1.split(separator: ".", omittingEmptySubsequences: false).compactMap { UInt8($0) }
        guard ip.count == 4, ip.map({ String($0) }).joined(separator: ".") == m.1,
              ip[0] == 10 || ip[0] == 172 && (16...31).contains(ip[1]) || ip[0] == 192 && ip[1] == 168,
              let address = URL(string: "https://\(m.1):\(port)/sync") else { return nil }
        host = String(m.1)
        url = address
        pin = String(m.3)
        token = String(m.4)
    }
}

final class Transfer: NSObject, URLSessionDownloadDelegate, @unchecked Sendable {
    let link: Pairing
    let progress: @Sendable (Double) -> Void
    private var reply: CheckedContinuation<URL, Error>?
    private var result: Result<URL, Error>?
    private var percent = -1
    private let error = ReadingError(message: "接收失败。请保持 Mac 同步窗口打开，检查本地网络权限并重新扫码。")
    init(_ link: Pairing, progress: @escaping @Sendable (Double) -> Void) {
        self.link = link
        self.progress = progress
    }
    func fetch() async throws -> URL {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.allowsCellularAccess = false
        configuration.timeoutIntervalForRequest = 25
        configuration.timeoutIntervalForResource = 1800
        configuration.urlCache = nil
        configuration.httpCookieStorage = nil
        configuration.urlCredentialStorage = nil
        let session = URLSession(configuration: configuration, delegate: self, delegateQueue: nil)
        defer { session.invalidateAndCancel() }
        var request = URLRequest(url: link.url)
        request.setValue("Bearer " + link.token, forHTTPHeaderField: "Authorization")
        let task = session.downloadTask(with: request)
        return try await withTaskCancellationHandler(operation: {
            try await withCheckedThrowingContinuation { continuation in
                reply = continuation
                task.resume()
            }
        }, onCancel: { task.cancel() })
    }
    func urlSession(_ session: URLSession, didReceive challenge: URLAuthenticationChallenge,
                    completionHandler: @escaping (URLSession.AuthChallengeDisposition, URLCredential?) -> Void) {
        let space = challenge.protectionSpace
        guard space.host == link.host, space.port == link.url.port,
              space.authenticationMethod == NSURLAuthenticationMethodServerTrust,
              let trust = space.serverTrust,
              let cert = (SecTrustCopyCertificateChain(trust) as? [SecCertificate])?.first,
              hex(SHA256.hash(data: SecCertificateCopyData(cert) as Data)) == link.pin else {
            completionHandler(.cancelAuthenticationChallenge, nil)
            return
        }
        completionHandler(.useCredential, URLCredential(trust: trust))
    }
    func urlSession(_ session: URLSession, task: URLSessionTask, willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest, completionHandler: @escaping (URLRequest?) -> Void) { completionHandler(nil) }
    func urlSession(_ session: URLSession, downloadTask: URLSessionDownloadTask, didWriteData bytesWritten: Int64,
                    totalBytesWritten written: Int64, totalBytesExpectedToWrite size: Int64) {
        guard (1...2_000_000_000).contains(size), written <= size else { downloadTask.cancel(); return }
        let value = Int(written * 100 / size)
        if value != percent { percent = value; progress(Double(value) / 100) }
    }
    func urlSession(_ session: URLSession, downloadTask: URLSessionDownloadTask, didFinishDownloadingTo location: URL) {
        guard let r = downloadTask.response as? HTTPURLResponse, r.statusCode == 200, r.url == link.url,
              (1...2_000_000_000).contains(r.expectedContentLength),
              (try? location.resourceValues(forKeys: [.fileSizeKey]).fileSize) == Int(r.expectedContentLength) else { return }
        result = Result {
            let temp = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
            try FileManager.default.moveItem(at: location, to: temp)
            return temp
        }
    }
    func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError taskError: Error?) {
        reply?.resume(with: result ?? .failure(error))
        reply = nil
    }
}
