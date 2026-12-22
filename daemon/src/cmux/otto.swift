// Otto's sidebar. `otto dashboard` and `otto chat` write it to ~/.config/cmux/sidebars/otto.swift: edits there are
// replaced; the source is src/cmux/otto.swift.
//
// Left: the pinned workspaces (Otto's chat), then one row per project with its parts' states. Right, past a line
// centred between the columns: the selected project's parts — workspaces titled "Project/part" — each with its state
// and agent, and its folder from Projects on with its branch. Its terminals are cmux's own tab bar's. Otto moves a
// workspace whose state changed to the top, so both columns list what changed last first. A workspace's state is its
// colour, which Otto sets; without one, the Claude sessions cmux sees in it.
//
// The marks are text (an emoji, ">_"), never Image(systemName:): cmux draws a symbol image made while its window's
// look is not settled (at launch, the sidebar shown again, light/dark, a row made while cmux is in the background) as
// nothing, and it stays so until the row is made again; text is drawn each time.
let current = workspaces.filter { $0.selected }.first

// "Otto/mac" → "Otto"; a pinned workspace has none; a title with no project ("zsh", "~/x") is in Other.
func projectOf(_ w: Workspace) -> String {
    if w.pinned { return "" }
    if !w.title.contains("/") { return "Other" }
    if w.title.hasPrefix("~") || w.title.hasPrefix("/") || w.title.hasPrefix(".") { return "Other" }
    return w.title.split(separator: "/")[0]
}

let project = current != nil ? projectOf(current) : ""

// A folder as the owner reads it: from Projects on ("/Users/me/Desktop/Projects/Otto/mac" → "Projects/Otto/mac"),
// else from the home folder ("~/Vault").
func place(_ path: String) -> String {
    let parts = path.split(separator: "/")
    let fromProjects = parts.reduce("") { $0 != "" ? "\($0)/\($1)" : ($1 == "Projects" ? "Projects" : "") }
    if fromProjects != "" { return fromProjects }
    if parts.count >= 2 && parts[0] == "Users" { return parts.dropFirst(2).reduce("~") { "\($0)/\($1)" } }
    return path
}

func stateOf(_ w: Workspace) -> String {
    if w.color != nil { return w.color.uppercased() }
    if w.agents == nil { return "" }
    if w.agents.filter { $0.status == "needs_input" }.count > 0 { return "#FF9F0A" }
    if w.agents.filter { $0.status == "working" }.count > 0 { return "#4C8DFF" }
    if w.agents.filter { $0.status == "ended" }.count > 0 { return "#30D158" }
    return "#8E8E93"
}

// Ordered by how much each needs the owner.
let states = [
    ["#FF9F0A", "needs you"],
    ["#FF453A", "failed"],
    ["#4C8DFF", "working"],
    ["#BF5AF2", "pending"],
    ["#30D158", "finished"],
    ["#8E8E93", "idle"]
]

let pinned = workspaces.filter { $0.pinned }
let agents = workspaces.filter { !$0.pinned }
let shown = project != "" ? workspaces.filter { projectOf($0) == project } : workspaces.filter { $0.selected }

HSplitView {
    HStack(spacing: 0) {
        VStack(alignment: .leading, spacing: 3) {
            ForEach(pinned) { w in
                let state = stateOf(w)
                VStack(alignment: .leading, spacing: 3) {
                    HStack(spacing: 7) {
                        Text(w.title == "Otto" ? "💬" : "📌").font(.system(size: 14)).frame(width: 22)
                        Text(w.title).font(.system(size: 14)).fontWeight(.semibold).lineLimit(1)
                        Spacer()
                        if state != "" {
                            Circle().fill(state).frame(width: 9, height: 9)
                        }
                    }
                    if let d = w.description {
                        Text(d).font(.system(size: 12)).foregroundColor(state != "" ? state : "secondary").lineLimit(1)
                    }
                }
                .padding(7)
                .background(w.selected ? "#8888882E" : "#00000000")
                .cornerRadius(6)
                .onTapGesture { cmux("workspace.select", workspace_id: w.id) }
            }
            if pinned.count > 0 {
                Divider()
            }
            ForEach(agents) { w in
                let name = projectOf(w)
                let parts = agents.filter { projectOf($0) == name }
                if parts.first.id == w.id {
                    VStack(alignment: .leading, spacing: 4) {
                        HStack(spacing: 7) {
                            if name == "Other" {
                                Text(">_").font(.system(size: 12)).monospaced().bold().foregroundColor("secondary").frame(width: 22)
                            } else {
                                Text("📁").font(.system(size: 14)).frame(width: 22)
                            }
                            Text(name).font(.system(size: 14)).fontWeight(.semibold).lineLimit(1)
                            Spacer()
                        }
                        HStack(spacing: 9) {
                            ForEach(states) { s in
                                let n = parts.filter { stateOf($0) == s[0] }.count
                                if n > 0 {
                                    HStack(spacing: 4) {
                                        Circle().fill(s[0]).frame(width: 8, height: 8)
                                        Text("\(n)").font(.system(size: 12)).foregroundColor(s[0])
                                    }
                                    .help("\(n) \(s[1])")
                                }
                            }
                            Spacer()
                        }
                    }
                    .padding(7)
                    .background(name == project ? "#8888882E" : "#00000000")
                    .cornerRadius(6)
                    .onTapGesture { cmux("workspace.select", workspace_id: w.id) }
                }
            }
            Spacer()
        }
        .padding(6)
        // The split's own handle, 10 wide past each column's 8 of margin, draws no line: this one is drawn at the
        // column's edge, and as much room before it keeps it halfway between the two columns' rows.
        Rectangle().fill("#00000000").frame(width: 10)
    }
    .overlay(alignment: .trailing) {
        Rectangle().fill("#8888885C").frame(width: 1).offset(x: 8, y: 0)
    }

    VStack(alignment: .leading, spacing: 5) {
        ForEach(shown) { w in
            let state = stateOf(w)
            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 7) {
                    Circle().fill(state != "" ? state : "#8E8E93").frame(width: 9, height: 9)
                    Text(projectOf(w) == "Other" || w.pinned ? w.title : w.title.split(separator: "/").last)
                        .font(.system(size: 14)).fontWeight(.semibold).lineLimit(1)
                    Spacer()
                    if w.unread > 0 {
                        Circle().fill("accent").frame(width: 8, height: 8)
                    }
                }
                if let d = w.description {
                    Text(d).font(.system(size: 12)).foregroundColor(state != "" ? state : "secondary").lineLimit(2)
                }
                Text(w.branch != nil ? "\(place(w.directory)) · \(w.branch)" : place(w.directory))
                    .font(.system(size: 12)).foregroundColor("secondary").lineLimit(1).truncationMode(.head)
            }
            .padding(7)
            .background(w.selected ? "#8888881F" : "#00000000")
            .cornerRadius(6)
            .onTapGesture { cmux("workspace.select", workspace_id: w.id) }
        }
        Spacer()
    }
    .padding(6)
}
