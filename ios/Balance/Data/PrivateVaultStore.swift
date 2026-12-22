import CryptoKit
import Foundation
import LocalAuthentication
import Security

struct PrivateVaultPayload: Codable, Equatable, Sendable {
    var accounts: [AccountRecord]
    var transactions: [TransactionRecord]

    static let empty = PrivateVaultPayload(
        accounts: [
            AccountRecord(
                id: AccountRecord.defaultPrivateId,
                name: "私密账户",
                kind: .custom,
                icon: "wallet",
                initialBalanceCents: 0,
                isPrivate: true,
                isDefault: true,
                sortOrder: 0,
                archived: false,
                createdAt: Date()
            )
        ],
        transactions: []
    )
}

final class PrivateVaultStore {
    private let vaultURL: URL
    private let defaults: UserDefaults
    private let keychainService: String
    private let testSymmetricKey: SymmetricKey?

    private let keyAccount = "balance.private.aes.key"
    private let passcodeAccount = "balance.private.passcode.hash"
    private let saltAccount = "balance.private.passcode.salt"

    init(
        vaultURL: URL? = nil,
        defaults: UserDefaults = .standard,
        keychainService: String = Bundle.main.bundleIdentifier ?? "date.shiverlight.balance",
        testSymmetricKey: SymmetricKey? = nil
    ) {
        if let vaultURL {
            self.vaultURL = vaultURL
        } else {
            let support = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first
                ?? FileManager.default.temporaryDirectory
            self.vaultURL = support.appendingPathComponent("private_vault.enc")
        }
        self.defaults = defaults
        self.keychainService = keychainService
        self.testSymmetricKey = testSymmetricKey
    }

    var isBiometricsEnabled: Bool {
        get { defaults.bool(forKey: "balance.private.biometrics") }
        set { defaults.set(newValue, forKey: "balance.private.biometrics") }
    }

    var isEntryHidden: Bool {
        get { defaults.bool(forKey: "balance.private.hideEntry") }
        set { defaults.set(newValue, forKey: "balance.private.hideEntry") }
    }

    var hasPasscode: Bool {
        if testSymmetricKey != nil {
            return defaults.data(forKey: "\(keychainService).test.passHash") != nil
        }
        return readKeychainData(account: passcodeAccount) != nil
    }

    func setPasscode(_ passcode: String) throws {
        let trimmed = passcode.trimmingCharacters(in: .whitespacesAndNewlines)
        guard trimmed.count >= 4 else {
            throw NSError(domain: "PrivateVault", code: 1, userInfo: [NSLocalizedDescriptionKey: "密码至少需要 4 位"])
        }
        var saltBytes = [UInt8](repeating: 0, count: 16)
        _ = SecRandomCopyBytes(kSecRandomDefault, saltBytes.count, &saltBytes)
        let salt = Data(saltBytes)
        let hash = sha256(passcode: trimmed, salt: salt)

        if testSymmetricKey != nil {
            defaults.set(salt, forKey: "\(keychainService).test.passSalt")
            defaults.set(hash, forKey: "\(keychainService).test.passHash")
        } else {
            try saveKeychainData(salt, account: saltAccount)
            try saveKeychainData(hash, account: passcodeAccount)
        }
    }

    func verifyPasscode(_ passcode: String) -> Bool {
        let trimmed = passcode.trimmingCharacters(in: .whitespacesAndNewlines)
        let salt: Data?
        let expected: Data?
        if testSymmetricKey != nil {
            salt = defaults.data(forKey: "\(keychainService).test.passSalt")
            expected = defaults.data(forKey: "\(keychainService).test.passHash")
        } else {
            salt = readKeychainData(account: saltAccount)
            expected = readKeychainData(account: passcodeAccount)
        }
        guard let salt, let expected else { return false }
        return sha256(passcode: trimmed, salt: salt) == expected
    }

    func canUseBiometrics() -> Bool {
        let ctx = LAContext()
        var err: NSError?
        return ctx.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: &err)
    }

    func authenticateWithBiometrics(reason: String = "验证身份以进入私密空间") async -> Bool {
        let ctx = LAContext()
        var err: NSError?
        guard ctx.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: &err) else {
            return false
        }
        return await withCheckedContinuation { continuation in
            ctx.evaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, localizedReason: reason) { success, _ in
                continuation.resume(returning: success)
            }
        }
    }

    func loadVault() throws -> PrivateVaultPayload {
        guard FileManager.default.fileExists(atPath: vaultURL.path) else {
            return .empty
        }
        let sealedData = try Data(contentsOf: vaultURL)
        guard !sealedData.isEmpty else { return .empty }
        let key = try getOrCreateSymmetricKey()
        let box = try AES.GCM.SealedBox(combined: sealedData)
        let plain = try AES.GCM.open(box, using: key)
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .iso8601
        var payload = try decoder.decode(PrivateVaultPayload.self, from: plain)
        if payload.accounts.isEmpty {
            payload.accounts = PrivateVaultPayload.empty.accounts
        }
        return payload
    }

    func saveVault(_ payload: PrivateVaultPayload) throws {
        let dir = vaultURL.deletingLastPathComponent()
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        let key = try getOrCreateSymmetricKey()
        let encoder = JSONEncoder()
        encoder.dateEncodingStrategy = .iso8601
        let plain = try encoder.encode(payload)
        let sealed = try AES.GCM.seal(plain, using: key)
        guard let combined = sealed.combined else {
            throw NSError(domain: "PrivateVault", code: 2, userInfo: [NSLocalizedDescriptionKey: "加密失败"])
        }
        try combined.write(to: vaultURL, options: [.atomic, .completeFileProtection])
    }

    private func sha256(passcode: String, salt: Data) -> Data {
        var input = Data()
        input.append(salt)
        input.append(Data(passcode.utf8))
        return Data(SHA256.hash(data: input))
    }

    private func getOrCreateSymmetricKey() throws -> SymmetricKey {
        if let testSymmetricKey { return testSymmetricKey }
        if let raw = readKeychainData(account: keyAccount) {
            return SymmetricKey(data: raw)
        }
        let newKey = SymmetricKey(size: .bits256)
        let rawData = newKey.withUnsafeBytes { Data($0) }
        try saveKeychainData(rawData, account: keyAccount)
        return newKey
    }

    private func readKeychainData(account: String) -> Data? {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: keychainService,
            kSecAttrAccount as String: account,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne
        ]
        var item: CFTypeRef?
        let status = SecItemCopyMatching(query as CFDictionary, &item)
        guard status == errSecSuccess else { return nil }
        return item as? Data
    }

    private func saveKeychainData(_ data: Data, account: String) throws {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: keychainService,
            kSecAttrAccount as String: account
        ]
        SecItemDelete(query as CFDictionary)
        let attrs: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: keychainService,
            kSecAttrAccount as String: account,
            kSecValueData as String: data,
            kSecAttrAccessible as String: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        ]
        let status = SecItemAdd(attrs as CFDictionary, nil)
        guard status == errSecSuccess else {
            throw NSError(domain: NSOSStatusErrorDomain, code: Int(status), userInfo: [NSLocalizedDescriptionKey: "Keychain 保存失败"])
        }
    }
}
