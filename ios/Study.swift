import Foundation
import Security
import SwiftUI

struct Profile: Decodable {
    let id, display_name, avatar_emoji: String
    let daily_target_minutes, starlight_points: Int
}
struct Session: Decodable {
    let id, subject, status, mode: String
    let planned_minutes, elapsed_seconds: Int
    let plan_id: String?
}
struct Member: Decodable {
    let profile: Profile
    let today_focus_minutes, streak_days: Int
    let active_focus: Session?
    let live_status_text: String
}
struct Pair: Decodable {
    let shared_starlight_points, today_co_study_minutes: Int
    let tree_stage_name: String
}
struct Overview: Decodable {
    let me: Member
    let partner: Member?
    let couple: Pair?
}
struct Plan: Identifiable, Decodable {
    let id, title, scope: String
    let target_minutes: Int
    let timer_mode: String?
    let my_completed, partner_completed: Bool
    let my_focused_minutes, partner_focused_minutes: Int?
    var isFree: Bool { timer_mode == "free" }
}
struct Agenda: Decodable {
    let my_tasks, shared_tasks, partner_tasks: [Plan]
}
struct Note: Identifiable, Decodable {
    let id, sender_name, receiver_id, message: String
    let read_at: Double?
}
struct Reward: Identifiable, Decodable {
    let id, title, status, pool_type: String
    let cost_points: Int
    let sort_order: Int?
    let redeemed_by: String?
    let redeemed_by_name: String?
}
struct Inbox: Decodable { let items: [Note] }
struct Shelf: Decodable { let rewards: [Reward] }
struct Login: Decodable { let token: String }
struct Invite: Decodable { let code: String }
struct Failure: Decodable { let detail: String }
struct Problem: LocalizedError {
    let message: String
    var errorDescription: String? { message }
}

enum Vault {
    static let query: [String: Any] = [
        kSecClass as String: kSecClassGenericPassword,
        kSecAttrService as String: "top.tiantaishiju.deskmate",
        kSecAttrAccount as String: "session"
    ]
    static func read() -> String? {
        var q = query
        q[kSecReturnData as String] = true
        var item: CFTypeRef?
        guard SecItemCopyMatching(q as CFDictionary, &item) == errSecSuccess,
              let data = item as? Data else { return nil }
        return String(data: data, encoding: .utf8)
    }
    static func save(_ token: String?) throws {
        let result = SecItemDelete(query as CFDictionary)
        guard result == errSecSuccess || result == errSecItemNotFound else {
            throw Problem(message: "无法清除钥匙串中的会话")
        }
        guard let token else { return }
        var q = query
        q[kSecValueData as String] = Data(token.utf8)
        q[kSecAttrAccessible as String] = kSecAttrAccessibleWhenUnlockedThisDeviceOnly
        guard SecItemAdd(q as CFDictionary, nil) == errSecSuccess else {
            throw Problem(message: "无法保存会话，请检查签名")
        }
    }
}

@MainActor final class Study: ObservableObject {
    @Published private(set) var token = Vault.read()
    @Published var overview: Overview?
    @Published var plans: Agenda?
    @Published var notes = [Note]()
    @Published var rewards = [Reward]()
    @Published var invite = ""
    @Published var error = ""
    @Published var busy = false
    var sampled = Date()
    private let client = URLSession(configuration: .ephemeral)

    func reset() {
        token = nil
        overview = nil
        plans = nil
        notes = []
        rewards = []
        invite = ""
        try? Vault.save(nil)
    }

    @discardableResult
    func call(_ route: String, _ body: [String: Any]? = nil) async throws -> Data {
        let url = URL(string: "https://tiantaishiju.top/twinstudy/api/v1/" + route)!
        var request = URLRequest(url: url, timeoutInterval: 15)
        if let token { request.setValue("Bearer " + token, forHTTPHeaderField: "Authorization") }
        if let body {
            request.httpMethod = "POST"
            request.setValue("application/json", forHTTPHeaderField: "Content-Type")
            request.httpBody = try JSONSerialization.data(withJSONObject: body)
        }
        let (data, response) = try await client.data(for: request)
        let code = (response as? HTTPURLResponse)?.statusCode ?? 0
        if code == 401 { reset() }
        guard (200..<300).contains(code) else {
            let failure = try? JSONDecoder().decode(Failure.self, from: data)
            throw Problem(message: failure?.detail ?? "服务暂不可用（\(code)）")
        }
        return data
    }

    func sync() async throws {
        let decoder = JSONDecoder()
        let info = try decoder.decode(Overview.self, from: await call("couple/overview"))
        sampled = Date()
        if info.partner?.profile.id != overview?.partner?.profile.id {
            plans = nil
            notes = []
            rewards = []
            invite = ""
        }
        overview = info
        plans = try decoder.decode(Agenda.self, from: await call("plans"))
        if info.partner != nil {
            notes = try decoder.decode(Inbox.self, from: await call("nudges")).items
            rewards = try decoder.decode(Shelf.self, from: await call("rewards")).rewards
        }
    }

    func perform(_ action: @escaping () async throws -> Void = {}) {
        guard !busy else { return }
        busy = true
        error = ""
        Task {
            defer { busy = false }
            do {
                try await action()
                if token != nil { try await sync() }
            } catch { self.error = error.localizedDescription }
        }
    }

    func post(_ route: String, _ body: [String: Any] = [:], done: @escaping () -> Void = {}) {
        perform {
            try await self.call(route, body)
            done()
        }
    }
}
