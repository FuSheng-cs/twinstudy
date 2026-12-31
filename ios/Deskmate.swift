import SwiftUI

@main struct DeskmateApp: App {
    var body: some Scene {
        WindowGroup {
            Desk().tint(Color(red: 0.18, green: 0.52, blue: 0.44))
        }
    }
}

struct Desk: View {
    @StateObject private var store = Study()
    @Environment(\.scenePhase) private var phase
    @State private var page = 0
    @State private var username = ""
    @State private var password = ""
    @State private var nickname = ""
    @State private var registering = false
    @State private var title = ""
    @State private var shared = false
    @State private var planFree = false
    @State private var minutes = 25
    @State private var subject = ""
    @State private var free = false
    @State private var message = ""
    @State private var code = ""
    @State private var unbind = false
    @State private var rewardTitle = ""
    @State private var cost = 50
    @State private var joint = false
    @State private var purchase: Reward?
    @State private var withdrawing: Reward?

    var body: some View {
        VStack(spacing: 0) {
            if !store.error.isEmpty {
                HStack {
                    Text(store.error).foregroundStyle(.red)
                    Button("重试同步") { store.perform() }.disabled(store.token == nil)
                    if store.token != nil && store.overview == nil {
                        Button("本机退出") { store.reset() }
                    }
                }.padding()
            }
            if store.token == nil {
                login
            } else if let info = store.overview {
                TabView(selection: $page) {
                    panel("今日共学") { agenda(info) }
                        .tabItem { Label("共学", systemImage: "books.vertical") }.tag(0)
                    panel("自习室") { room(info) }
                        .tabItem { Label("自习室", systemImage: "timer") }.tag(1)
                    panel("暖心互动") { interaction(info) }
                        .tabItem { Label("互动", systemImage: "heart") }.tag(2)
                    panel("我的") { account(info) }
                        .tabItem { Label("我的", systemImage: "person") }.tag(3)
                }
            } else if store.busy { ProgressView("正在同步") }
        }
        .disabled(store.busy)
        .onChange(of: store.token) { _ in
            page = 0
            title = ""; subject = ""; code = ""; message = ""; rewardTitle = ""
            shared = false; planFree = false; purchase = nil; withdrawing = nil; unbind = false
        }
        .onChange(of: store.overview?.partner?.profile.id) { _ in
            shared = false; purchase = nil; withdrawing = nil; message = ""; rewardTitle = ""; unbind = false
        }
        .task(id: phase) {
            while !Task.isCancelled && phase == .active {
                if store.token != nil {
                    if let s = store.overview?.me.active_focus, s.status == "running" {
                        store.post("focus/\(s.id)/heartbeat", ["action": "tick"])
                    } else { store.perform() }
                }
                try? await Task.sleep(nanoseconds: 30_000_000_000)
            }
        }
    }

    func panel<Content: View>(_ name: String, @ViewBuilder content: () -> Content) -> some View {
        NavigationStack {
            List { content() }
                .listStyle(.insetGrouped)
                .navigationTitle(name)
                .toolbar {
                    Button { store.perform() } label: { Label("同步", systemImage: "arrow.clockwise") }
                }
        }
    }

    var login: some View {
        ScrollView {
            VStack(spacing: 20) {
                Image(systemName: "book.closed.fill").font(.system(size: 60)).foregroundStyle(.tint)
                Text("同桌").font(.largeTitle.bold())
                Text("隔着屏幕，也做彼此的同桌。").foregroundStyle(.secondary)
                TextField("用户名", text: $username).textInputAutocapitalization(.never).autocorrectionDisabled()
                if registering { TextField("昵称", text: $nickname) }
                SecureField("密码", text: $password)
                Button(registering ? "创建账号" : "登录同桌") {
                    var fields = ["username": username, "password": password]
                    if registering { fields["display_name"] = nickname }
                    let path = registering ? "auth/register" : "auth/login"
                    store.perform {
                        let data = try await store.call(path, fields)
                        let token = try JSONDecoder().decode(Login.self, from: data).token
                        password = ""
                        try Vault.save(token)
                        store.token = token
                    }
                }.buttonStyle(.borderedProminent).disabled(username.isEmpty || password.isEmpty)
                Button(registering ? "已有账号，去登录" : "注册新账号") { registering.toggle() }
                Text("同步至 tiantaishiju.top").font(.caption).foregroundStyle(.secondary)
            }.textFieldStyle(.roundedBorder).padding(32).frame(maxWidth: 450).padding(.top, 55)
        }
    }

    @ViewBuilder func agenda(_ info: Overview) -> some View {
        Section {
            VStack(alignment: .leading, spacing: 14) {
                Text("\(info.me.profile.avatar_emoji)  \(info.me.profile.display_name) · 连续 \(info.me.streak_days) 天")
                Text("\(info.me.today_focus_minutes) / \(info.me.profile.daily_target_minutes) 分钟")
                    .font(.title.bold()).monospacedDigit()
                ProgressView(value: min(1, Double(info.me.today_focus_minutes) / Double(max(1, info.me.profile.daily_target_minutes))))
            }.padding(.vertical, 12)
        }
        Section("新计划") {
            TextField("今天想完成什么？", text: $title)
            Picker("计时模式", selection: $planFree) {
                Text("番茄钟").tag(false)
                Text("自由计时").tag(true)
            }.pickerStyle(.segmented)
            if !planFree {
                Stepper("目标 \(minutes) 分钟", value: $minutes, in: 5...240, step: 5)
            }
            if info.partner != nil { Toggle("共同计划", isOn: $shared) }
            Button("添加计划") {
                var body: [String: Any] = [
                    "title": title,
                    "category": "其他",
                    "target_minutes": planFree ? 0 : minutes,
                    "scope": shared && info.partner != nil ? "shared" : "personal"
                ]
                if planFree { body["timer_mode"] = "free" }
                store.post("plans", body) { title = "" }
            }.disabled(title.isEmpty || title.count > 60)
        }
        if let plans = store.plans {
            let myTasks = plans.my_tasks.sorted { !$0.my_completed && $1.my_completed }
            let sharedTasks = plans.shared_tasks.sorted { !$0.my_completed && $1.my_completed }
            let partnerTasks = plans.partner_tasks.sorted { !$0.partner_completed && $1.partner_completed }
            Section("我的计划") {
                if myTasks.isEmpty { Text("还没有个人计划").foregroundStyle(.secondary) }
                ForEach(myTasks) { planRow($0, info) }
            }
            if let partner = info.partner {
                Section("共同计划") {
                    ForEach(sharedTasks) { planRow($0, info) }
                }
                Section(partner.profile.display_name + " 的计划") {
                    ForEach(partnerTasks) { p in
                        VStack(alignment: .leading, spacing: 2) {
                            Label(p.title, systemImage: p.partner_completed ? "checkmark.circle.fill" : "circle")
                                .strikethrough(p.partner_completed)
                            if let focused = p.partner_focused_minutes, focused > 0 {
                                Text("已专注 \(focused) 分钟").font(.caption).foregroundStyle(.secondary)
                            }
                        }
                    }
                }
            }
        }
    }

    func planRow(_ p: Plan, _ info: Overview) -> some View {
        let focused = p.my_focused_minutes ?? 0
        let isActivePlan = info.me.active_focus?.plan_id == p.id
        return HStack(alignment: .center, spacing: 8) {
            Button {
                store.post("plans/\(p.id)/toggle", ["completed": !p.my_completed])
            } label: {
                VStack(alignment: .leading, spacing: 2) {
                    Label(p.title, systemImage: p.my_completed ? "checkmark.circle.fill" : "circle")
                        .strikethrough(p.my_completed)
                    if focused > 0 || p.scope == "shared" {
                        HStack(spacing: 6) {
                            if focused > 0 {
                                Text("已专注 \(focused) 分钟").foregroundStyle(.secondary)
                            }
                            if p.scope == "shared" {
                                Text(p.partner_completed ? "同桌已完成" : "同桌未完成").foregroundStyle(.secondary)
                            }
                        }.font(.caption)
                    }
                }
            }
            Spacer()
            if isActivePlan {
                Button("专注中") {
                    page = 1
                }
                .buttonStyle(.borderedProminent)
                .controlSize(.small)
            } else {
                Button(p.isFree ? "自由计时" : "\(p.target_minutes) 分钟") {
                    store.post("focus/start", [
                        "subject": String(p.title.prefix(40)),
                        "mode": p.isFree ? "free" : "pomodoro",
                        "planned_minutes": p.isFree ? 0 : min(p.target_minutes, 240),
                        "plan_id": p.id
                    ]) { page = 1 }
                }.disabled(info.me.active_focus != nil)
            }
        }.buttonStyle(.borderless)
    }

    private func linkedPlan(for session: Session) -> Plan? {
        guard let planId = session.plan_id, let plans = store.plans else { return nil }
        return (plans.my_tasks + plans.shared_tasks).first { $0.id == planId }
    }

    @ViewBuilder func room(_ info: Overview) -> some View {
        if let s = info.me.active_focus {
            Section {
                VStack(spacing: 20) {
                    VStack(spacing: 8) {
                        Text(s.subject).font(.title2.bold())
                        if let linked = linkedPlan(for: s) {
                            Label(
                                linked.my_completed ? "关联计划 · \(linked.title)（已打卡）" : "关联计划 · \(linked.title)",
                                systemImage: linked.my_completed ? "checkmark.circle.fill" : "pin"
                            )
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .lineLimit(1)
                            if !linked.my_completed {
                                Button {
                                    store.post("plans/\(linked.id)/toggle", ["completed": true])
                                } label: {
                                    Label("完成计划打卡", systemImage: "checkmark.circle")
                                }
                                .buttonStyle(.bordered)
                                .controlSize(.small)
                            }
                        }
                    }
                    TimelineView(.periodic(from: .now, by: 1)) { tick in
                        let delta = s.status == "running" ? max(0, Int(tick.date.timeIntervalSince(store.sampled))) : 0
                        let elapsed = s.elapsed_seconds + delta
                        let shown = s.mode == "free" ? min(14400, elapsed) : max(0, s.planned_minutes * 60 - elapsed)
                        Text(String(format: "%02d:%02d", shown / 60, shown % 60))
                            .font(.system(size: 82, weight: .medium, design: .rounded)).monospacedDigit()
                            .lineLimit(1).minimumScaleFactor(0.45)
                        Text(s.status == "paused" ? "已暂停" : (shown == 0 && s.mode != "free" ? "时间到，点完成保存" : "专注中"))
                    }
                    HStack {
                        Button(s.status == "running" ? "暂停" : "继续") {
                            store.post("focus/\(s.id)/heartbeat", ["action": s.status == "running" ? "pause" : "resume"])
                        }.buttonStyle(.bordered)
                        Button("完成并保存") { store.post("focus/\(s.id)/finish") }.buttonStyle(.borderedProminent)
                    }
                }.frame(maxWidth: .infinity).padding(.vertical, 32)
            }
        } else {
            Section("开始专注") {
                TextField("学习内容", text: $subject)
                Picker("模式", selection: $free) {
                    Text("番茄钟").tag(false)
                    Text("正计时").tag(true)
                }.pickerStyle(.segmented)
                if !free { Stepper("\(minutes) 分钟", value: $minutes, in: 5...240, step: 5) }
                Button("开始学习") {
                    store.post("focus/start", ["subject": subject.isEmpty ? "自主学习" : subject,
                                              "mode": free ? "free" : "pomodoro", "planned_minutes": free ? 0 : minutes])
                }.disabled(subject.count > 40)
            }
        }
        if let other = info.partner { Section(other.profile.display_name) { Text(other.live_status_text) } }
    }

    @ViewBuilder func interaction(_ info: Overview) -> some View {
        if let pair = info.couple, let other = info.partner {
            Section("共学树 · \(pair.tree_stage_name)") {
                Text("今天和 \(other.profile.display_name) 同频共学 \(pair.today_co_study_minutes) 分钟")
                Text("个人星光 \(info.me.profile.starlight_points) · 共同星光 \(pair.shared_starlight_points)")
            }
            Section("轻拍一下") {
                TextField("给同桌留句话", text: $message)
                Button("发送") { store.post("nudges", ["kind": "cheer", "message": message]) { message = "" } }
                    .disabled(message.isEmpty || message.count > 120)
                ForEach(store.notes) { n in
                    HStack {
                        Text("\(n.sender_name) · \(n.message)")
                        Spacer()
                        if n.receiver_id == info.me.profile.id && n.read_at == nil {
                            Button("收到") { store.post("nudges/\(n.id)/ack") }
                        }
                    }
                }
            }
            let shelf = store.rewards.filter { $0.status == "available" }
            let vault = store.rewards.filter { $0.status != "available" }
            Section("约定奖励券") {
                DisclosureGroup("新建约定") {
                    TextField("奖励名称", text: $rewardTitle)
                    Stepper("\(cost) 星光", value: $cost, in: 10...5000, step: 10)
                    Toggle("使用共同星光", isOn: $joint)
                    Button("加入货架") {
                        store.post("rewards", ["title": rewardTitle, "cost_points": cost, "pool_type": joint ? "shared" : "personal"]) { rewardTitle = "" }
                    }.disabled(rewardTitle.isEmpty || rewardTitle.count > 40)
                }
                ForEach(shelf) { r in
                    HStack {
                        Text("\(r.title) · \(r.cost_points) \(r.pool_type == "shared" ? "共同" : "个人")星光")
                        Spacer()
                        Button("兑换") { purchase = r }.buttonStyle(.borderless)
                    }
                }
                .onMove { source, destination in
                    var reordered = shelf
                    reordered.move(fromOffsets: source, toOffset: destination)
                    let ids = reordered.map(\.id)
                    if ids.count >= 2 && ids != shelf.map(\.id) {
                        store.post("rewards/reorder", ["reward_ids": ids])
                    }
                }
            }.alert(item: $purchase) { r in
                let redeem = r.status == "available"
                return Alert(title: Text(redeem ? "花费 \(r.cost_points) 星光兑换「\(r.title)」？" : "确认已兑现「\(r.title)」？"),
                             primaryButton: .default(Text("确认")) {
                    store.post("rewards/\(r.id)/" + (redeem ? "redeem" : "fulfill"))
                }, secondaryButton: .cancel(Text("取消")))
            }
            if !vault.isEmpty {
                Section("已兑券夹") {
                    ForEach(vault) { r in
                        HStack {
                            Text("\(r.title) · \(r.cost_points) \(r.pool_type == "shared" ? "共同" : "个人")星光")
                            Spacer()
                            if r.status == "fulfilled" {
                                Text("已兑现").foregroundStyle(.secondary)
                            } else {
                                Button("撤回") { withdrawing = r }.foregroundStyle(.orange)
                                Button("标记兑现") { purchase = r }
                            }
                        }.buttonStyle(.borderless)
                    }
                }.alert(item: $withdrawing) { r in
                    let target = r.pool_type == "shared" ? "共同星光池" : (r.redeemed_by == info.me.profile.id ? "你的个人星光池" : "\(r.redeemed_by_name ?? "伴侣") 的个人星光池")
                    return Alert(
                        title: Text("撤回「\(r.title)」？"),
                        message: Text("撤回后将退还 \(r.cost_points) 星光至\(target)，该待兑现记录会被移除。"),
                        primaryButton: .destructive(Text("确认撤回")) {
                            store.post("rewards/\(r.id)/withdraw")
                        },
                        secondaryButton: .cancel(Text("保留"))
                    )
                }
            }
        } else { Button("去「我的」邀请同桌") { page = 3 } }
    }

    @ViewBuilder func account(_ info: Overview) -> some View {
        Section(info.me.profile.display_name) {
            Text("个人星光 · \(info.me.profile.starlight_points)")
            if let partner = info.partner {
                Text("我的同桌 · \(partner.profile.display_name)")
                Button("解除配对", role: .destructive) { unbind = true }
                    .confirmationDialog("解除后双方将无法继续访问这段配对的共同内容", isPresented: $unbind, titleVisibility: .visible) {
                        Button("确认解除", role: .destructive) { store.post("couple/unbind") }
                    }
            } else {
                Button("生成邀请码") {
                    store.perform {
                        let data = try await store.call("couple/invite", [:])
                        store.invite = try JSONDecoder().decode(Invite.self, from: data).code
                    }
                }
                if !store.invite.isEmpty { Text(store.invite).font(.title).textSelection(.enabled) }
                TextField("输入同桌的邀请码", text: $code).autocorrectionDisabled()
                Button("配对") { store.post("couple/bind", ["code": code]) { code = "" } }.disabled(code.isEmpty)
            }
        }
        Button("退出登录", role: .destructive) { store.post("auth/logout") { store.reset() } }
    }
}
