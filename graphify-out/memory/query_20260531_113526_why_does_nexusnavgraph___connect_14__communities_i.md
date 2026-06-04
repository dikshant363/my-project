---
type: "query"
date: "2026-05-31T11:35:26.536283+00:00"
question: "Why does NexusNavGraph() connect 14+ communities including Vault Crypto, Storage Permission, Scanner, Embeddings, FileCard, and Vault Screen?"
contributor: "graphify"
source_nodes: ["NexusNavGraph()", "NexusRoute", "NexusRootShell()", "SuggestionsScreen()", "VaultScreen()", "TrashScreen()", "SettingsScreen()", "StoragePermissionHelper", "Vault Crypto", "Scanner (WalkDir)"]
---

# Q: Why does NexusNavGraph() connect 14+ communities including Vault Crypto, Storage Permission, Scanner, Embeddings, FileCard, and Vault Screen?

## Answer

Expanded from query via vocab: [nav navigation graph route screen composable vault crypto storage permission scanner embedding]. NexusNavGraph() at android/app/.../navigation/NexusNavGraph.kt:40 has degree 19, directly references 14 leaf screen composables + NexusRootShell + NexusRoute + NavHostController. Each leaf screen lives in its own dependency-defined community, so this single file is the only place in the codebase touching all 15 1-hop communities (27 at 3-hop). Highest betweenness centrality (0.045) in project = many cross-community shortest paths route through here. Surprising mappings surfaced: SuggestionsScreen→Storage Permission Helper community (couples screen to permission gate), TrashScreen→Scanner (WalkDir) community, SettingsScreen→Vault Crypto community (drags crypto deps into Settings via vault enrollment UI). Architectural read: this is the canonical coupling bottleneck; refactor option is per-feature nav extensions reducing degree 19 to ~5.

## Source Nodes

- NexusNavGraph()
- NexusRoute
- NexusRootShell()
- SuggestionsScreen()
- VaultScreen()
- TrashScreen()
- SettingsScreen()
- StoragePermissionHelper
- Vault Crypto
- Scanner (WalkDir)