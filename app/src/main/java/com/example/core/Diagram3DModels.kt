package com.example.core

import androidx.compose.ui.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class BuilderTab(val label: String) {
    BUILD("Build"),
    EDIT("Edit"),
    TEXT("Links")
}

enum class DiagramViewMode(val label: String) {
    EXTERIOR("Exterior"),
    INTERIOR("Interior"),
    XRAY("X-Ray"),
    EXPLODED("Exploded")
}

enum class PartRole3D {
    SITE,
    STRUCTURE,
    ROOF,
    INTERIOR,
    DETAIL
}

enum class NodeShape3D(val label: String) {
    CUBE("Box"),
    ROOF("Roof"),
    SPHERE("Sphere"),
    CYLINDER("Cylinder"),
    DIAMOND("Diamond"),
    PRISM("Hex")
}

data class DiagramNode3D(
    val id: Int,
    val label: String,
    val layer: Int = 0,
    val shape: NodeShape3D = NodeShape3D.CUBE,
    val colorIndex: Int = 0,
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f,
    val scaleX: Float = 0.65f,
    val scaleY: Float = 0.65f,
    val scaleZ: Float = 0.65f,
    val showLabel: Boolean = true,
    val isAccent: Boolean = false,
    val role: PartRole3D = PartRole3D.STRUCTURE
)

data class DiagramEdge3D(
    val fromId: Int,
    val toId: Int,
    val label: String = ""
)

data class SmartBuildResult(
    val title: String,
    val nodes: List<DiagramNode3D>,
    val edges: List<DiagramEdge3D>,
    val nextId: Int,
    val defaultYaw: Float = 0.62f,
    val defaultPitch: Float = 0.36f,
    val defaultZoom: Float = 1.0f,
    val isArchitectural: Boolean = false
)

/**
 * Rich, high-contrast 3D palette suitable for both architectural models and tech diagrams.
 */
val diagram3DPalette: List<Color> = listOf(
    Color(0xFF22D3EE), // 0: Cyan
    Color(0xFF3B82F6), // 1: Electric Blue
    Color(0xFF34D399), // 2: Emerald Green
    Color(0xFFFBBF24), // 3: Amber Gold
    Color(0xFF818CF8), // 4: Soft Indigo
    Color(0xFFE2E8F0), // 5: Architectural White / Cream
    Color(0xFF64748B), // 6: Concrete Slate
    Color(0xFF92400E), // 7: Warm Wood / Door
    Color(0xFFDC6B4A), // 8: Terracotta Roof
    Color(0xFF166534), // 9: Garden Lawn / Foliage
    Color(0xFF38BDF8), // 10: Glass Sky Blue
    Color(0xFFF472B6)  // 11: Rose Accent
)

object Smart3DBlueprintBuilder {

    fun shouldSmartBuild(raw: String): Boolean {
        val text = raw.trim().lowercase()
        if (text.isEmpty()) return false
        if (text.contains("->") || text.contains("=>") || text.contains("→")) return true
        val keywords = listOf(
            "home", "house", "villa", "flat", "apartment", "building", "floor plan",
            "floorplan", "bungalow", "mansion", "cottage", "office", "room", "bedroom",
            "kitchen", "architecture", "system", "backend", "frontend", "api", "database",
            "login", "auth", "cloud", "server", "network", "router", "iot", "security",
            "workflow", "pipeline", "process", "roadmap", "funnel", "solar", "planet",
            "car", "vehicle", "ev", "truck", "design", "make ", "made ", "build ",
            "create ", "draw ", "diagram", "blueprint", "3d "
        )
        return keywords.any { text.contains(it) } || (text.contains(",") && text.split(",").size >= 2)
    }

    fun buildFromPrompt(raw: String, startId: Int = 1): SmartBuildResult {
        val prompt = raw.trim()
        val low = prompt.lowercase()

        // 1. Explicit arrow links (e.g. A -> B -> C)
        if (low.contains("->") || low.contains("=>") || low.contains("→")) {
            return buildFromArrowLinks(prompt, startId)
        }

        // 2. Comma-separated parts
        if (prompt.contains(",") && prompt.split(",").count { it.isNotBlank() } >= 2) {
            val parts = prompt.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            return buildFlowBlueprint(
                title = "3D Flow (${parts.size} parts)",
                stages = parts,
                startId = startId
            )
        }

        // 3. Home / House / Villa / Building / Floor Plan
        if (listOf("home", "house", "villa", "bungalow", "mansion", "cottage", "apartment", "flat", "floor plan", "floorplan", "building").any { low.contains(it) }) {
            return buildHomeDesign(startId)
        }

        // 4. Single Room / Office / Bedroom / Kitchen
        if (listOf("room", "bedroom", "kitchen", "office", "studio").any { low.contains(it) }) {
            return buildRoomInterior(prompt, startId)
        }

        // 5. Solar System / Space
        if (listOf("solar", "planet", "space", "galaxy", "orbit").any { low.contains(it) }) {
            return buildSolarSystem(startId)
        }

        // 6. Car / Vehicle
        if (listOf("car", "vehicle", "truck", "ev", "automobile").any { low.contains(it) }) {
            return buildCarDesign(startId)
        }

        // 7. Network / Server / Security
        if (listOf("network", "router", "firewall", "server", "iot", "security", "wifi").any { low.contains(it) }) {
            return buildNetworkBlueprint(startId)
        }

        // 8. App / Software / API / Database / Auth / System
        if (listOf("app", "software", "architecture", "system", "backend", "frontend", "api", "database", "login", "auth", "cloud", "web", "website").any { low.contains(it) }) {
            return buildAppArchitecture(startId)
        }

        // 9. Workflow / Pipeline / Process / Roadmap
        if (listOf("workflow", "pipeline", "process", "roadmap", "funnel", "plan").any { low.contains(it) }) {
            return buildFlowBlueprint(
                title = "3D Workflow",
                stages = listOf("Discover", "Design", "Build", "Test", "Launch"),
                startId = startId
            )
        }

        // 10. Clean general multi-block blueprint around the user's topic
        val cleanTitle = prompt
            .replace(Regex("^(make|made|create|build|draw|design)\\s+(a|an|the)?\\s*", RegexOption.IGNORE_CASE), "")
            .trim()
            .replaceFirstChar { it.uppercase() }
            .take(28)
            .ifBlank { "3D Blueprint" }

        return buildTopicBlueprint(cleanTitle, startId)
    }

    private fun buildHomeDesign(startId: Int): SmartBuildResult {
        var id = startId
        val nodes = mutableListOf<DiagramNode3D>()
        fun add(
            label: String,
            layer: Int,
            shape: NodeShape3D,
            color: Int,
            x: Float,
            y: Float,
            z: Float,
            sx: Float,
            sy: Float,
            sz: Float,
            showLabel: Boolean = true,
            isAccent: Boolean = false,
            role: PartRole3D = PartRole3D.STRUCTURE
        ): Int {
            val cur = id++
            nodes += DiagramNode3D(cur, label, layer, shape, color, x, y, z, sx, sy, sz, showLabel, isAccent, role)
            return cur
        }

        // Ground & site (Layer 0)
        add("Garden Lawn", 0, NodeShape3D.CUBE, 9, 0f, -0.58f, 0f, 3.70f, 0.10f, 3.16f, showLabel = false, role = PartRole3D.SITE)
        add("Foundation", 0, NodeShape3D.CUBE, 6, 0f, -0.47f, -0.02f, 2.40f, 0.12f, 1.90f, showLabel = false, role = PartRole3D.SITE)
        add("Driveway", 0, NodeShape3D.CUBE, 6, 0.80f, -0.51f, 1.22f, 0.74f, 0.05f, 0.78f, showLabel = false, role = PartRole3D.SITE)
        add("Entry Porch", 0, NodeShape3D.CUBE, 5, -0.35f, -0.45f, 1.04f, 0.86f, 0.10f, 0.40f, showLabel = false, role = PartRole3D.SITE)

        // Room Floor Zones (always visible in Interior / X-Ray / Exploded!)
        val living = add("Living Room", 1, NodeShape3D.CUBE, 0, -0.55f, -0.39f, 0.43f, 1.08f, 0.05f, 0.84f, showLabel = true, role = PartRole3D.INTERIOR)
        val kitchen = add("Kitchen", 1, NodeShape3D.CUBE, 3, 0.56f, -0.39f, 0.43f, 1.00f, 0.05f, 0.84f, showLabel = true, role = PartRole3D.INTERIOR)
        val bedroom = add("Master Bed", 1, NodeShape3D.CUBE, 4, -0.55f, -0.39f, -0.45f, 1.08f, 0.05f, 0.80f, showLabel = true, role = PartRole3D.INTERIOR)
        val bath = add("Bath / Study", 1, NodeShape3D.CUBE, 2, 0.56f, -0.39f, -0.45f, 1.00f, 0.05f, 0.80f, showLabel = true, role = PartRole3D.INTERIOR)

        // Low Interior Partition Walls (visible in Interior & X-Ray so rooms stay clearly divided)
        add("Mid Divider", 1, NodeShape3D.CUBE, 5, 0.02f, -0.06f, -0.02f, 0.07f, 0.62f, 1.72f, showLabel = false, role = PartRole3D.INTERIOR)
        add("Hall Wall", 1, NodeShape3D.CUBE, 5, -0.02f, -0.06f, -0.02f, 2.18f, 0.62f, 0.07f, showLabel = false, role = PartRole3D.INTERIOR)

        // === REAL INTERIOR FURNITURE (visible inside in Interior, X-Ray & Exploded modes!) ===
        // Living Room furniture
        add("Sofa", 1, NodeShape3D.CUBE, 1, -0.78f, -0.22f, 0.42f, 0.30f, 0.28f, 0.62f, showLabel = true, role = PartRole3D.INTERIOR)
        add("Coffee Table", 1, NodeShape3D.CUBE, 7, -0.44f, -0.30f, 0.44f, 0.24f, 0.14f, 0.36f, showLabel = false, role = PartRole3D.INTERIOR)
        add("TV Console", 1, NodeShape3D.CUBE, 6, -0.18f, -0.24f, 0.44f, 0.12f, 0.22f, 0.44f, showLabel = false, role = PartRole3D.INTERIOR)
        // Kitchen furniture
        add("Kitchen Counter", 1, NodeShape3D.CUBE, 5, 0.88f, -0.20f, 0.36f, 0.24f, 0.32f, 0.72f, showLabel = false, role = PartRole3D.INTERIOR)
        add("Kitchen Island", 1, NodeShape3D.CUBE, 8, 0.48f, -0.22f, 0.46f, 0.34f, 0.28f, 0.26f, showLabel = true, role = PartRole3D.INTERIOR)
        add("Stove Top", 1, NodeShape3D.CUBE, 11, 0.86f, -0.02f, 0.22f, 0.20f, 0.04f, 0.22f, showLabel = false, role = PartRole3D.INTERIOR)
        // Master Bedroom furniture
        add("King Bed", 1, NodeShape3D.CUBE, 11, -0.62f, -0.25f, -0.50f, 0.54f, 0.22f, 0.58f, showLabel = true, role = PartRole3D.INTERIOR)
        add("Pillow L", 1, NodeShape3D.CUBE, 5, -0.74f, -0.12f, -0.70f, 0.20f, 0.07f, 0.12f, showLabel = false, role = PartRole3D.INTERIOR)
        add("Pillow R", 1, NodeShape3D.CUBE, 5, -0.50f, -0.12f, -0.70f, 0.20f, 0.07f, 0.12f, showLabel = false, role = PartRole3D.INTERIOR)
        add("Wardrobe", 1, NodeShape3D.CUBE, 7, -0.18f, -0.10f, -0.52f, 0.22f, 0.52f, 0.52f, showLabel = false, role = PartRole3D.INTERIOR)
        // Bath / Study furniture
        add("Study Desk", 1, NodeShape3D.CUBE, 7, 0.52f, -0.20f, -0.68f, 0.60f, 0.26f, 0.24f, showLabel = true, role = PartRole3D.INTERIOR)
        add("Bath Tub", 1, NodeShape3D.CUBE, 10, 0.78f, -0.26f, -0.26f, 0.34f, 0.20f, 0.42f, showLabel = false, role = PartRole3D.INTERIOR)

        // === OUTER SHELL WALLS (solid in Exterior, hidden in Interior, see-through glass in X-Ray) ===
        add("Living Wall", 1, NodeShape3D.CUBE, 5, -0.55f, 0.02f, 0.42f, 1.12f, 0.82f, 0.88f, showLabel = false, role = PartRole3D.STRUCTURE)
        add("Kitchen Wall", 1, NodeShape3D.CUBE, 3, 0.56f, 0.02f, 0.42f, 1.04f, 0.82f, 0.88f, showLabel = false, role = PartRole3D.STRUCTURE)
        add("Bedroom Wall", 1, NodeShape3D.CUBE, 4, -0.55f, 0.02f, -0.46f, 1.12f, 0.82f, 0.84f, showLabel = false, role = PartRole3D.STRUCTURE)
        add("Bath Wall", 1, NodeShape3D.CUBE, 0, 0.56f, 0.02f, -0.46f, 1.04f, 0.82f, 0.84f, showLabel = false, role = PartRole3D.STRUCTURE)

        // Exterior doors, windows & porch pillars
        add("Front Door", 1, NodeShape3D.CUBE, 7, -0.35f, -0.09f, 0.89f, 0.28f, 0.54f, 0.06f, showLabel = false, isAccent = true, role = PartRole3D.DETAIL)
        add("Window L", 1, NodeShape3D.CUBE, 10, -0.86f, 0.08f, 0.89f, 0.34f, 0.28f, 0.05f, showLabel = false, isAccent = true, role = PartRole3D.DETAIL)
        add("Window R", 1, NodeShape3D.CUBE, 10, 0.56f, 0.08f, 0.89f, 0.54f, 0.28f, 0.05f, showLabel = false, isAccent = true, role = PartRole3D.DETAIL)
        add("Side Window", 1, NodeShape3D.CUBE, 10, 1.11f, 0.08f, -0.10f, 0.05f, 0.28f, 0.56f, showLabel = false, isAccent = true, role = PartRole3D.DETAIL)
        add("Side Win L", 1, NodeShape3D.CUBE, 10, -1.14f, 0.08f, -0.15f, 0.05f, 0.28f, 0.52f, showLabel = false, isAccent = true, role = PartRole3D.DETAIL)
        add("Porch Pillar L", 1, NodeShape3D.CYLINDER, 5, -0.72f, -0.01f, 1.18f, 0.11f, 0.78f, 0.11f, showLabel = false, role = PartRole3D.DETAIL)
        add("Porch Pillar R", 1, NodeShape3D.CYLINDER, 5, 0.02f, -0.01f, 1.18f, 0.11f, 0.78f, 0.11f, showLabel = false, role = PartRole3D.DETAIL)

        // Yard tree
        add("Tree Trunk", 1, NodeShape3D.CYLINDER, 7, -1.48f, -0.18f, 0.86f, 0.14f, 0.64f, 0.14f, showLabel = false, role = PartRole3D.SITE)
        add("Garden Tree", 2, NodeShape3D.SPHERE, 2, -1.48f, 0.28f, 0.86f, 0.52f, 0.50f, 0.52f, showLabel = false, role = PartRole3D.SITE)

        // Roof & upper awning (hidden in Interior cutaway, ghosted in X-Ray, lifted in Exploded)
        add("Porch Awning", 2, NodeShape3D.CUBE, 8, -0.35f, 0.42f, 1.04f, 0.94f, 0.10f, 0.46f, showLabel = false, role = PartRole3D.ROOF)
        add("Roof", 2, NodeShape3D.ROOF, 8, 0f, 0.84f, -0.02f, 2.54f, 0.82f, 2.04f, showLabel = false, role = PartRole3D.ROOF)
        add("Chimney", 2, NodeShape3D.CUBE, 6, 0.58f, 0.96f, -0.45f, 0.26f, 0.58f, 0.26f, showLabel = false, role = PartRole3D.ROOF)

        val edges = listOf(
            DiagramEdge3D(living, kitchen, ""),
            DiagramEdge3D(living, bedroom, ""),
            DiagramEdge3D(kitchen, bath, "")
        )

        return SmartBuildResult(
            title = "3D Home Design",
            nodes = nodes,
            edges = edges,
            nextId = id,
            defaultYaw = 0.64f,
            defaultPitch = 0.38f,
            defaultZoom = 0.95f,
            isArchitectural = true
        )
    }

    private fun buildRoomInterior(prompt: String, startId: Int): SmartBuildResult {
        var id = startId
        val nodes = mutableListOf<DiagramNode3D>()
        fun add(
            label: String, layer: Int, shape: NodeShape3D, color: Int,
            x: Float, y: Float, z: Float, sx: Float, sy: Float, sz: Float, showLabel: Boolean = true
        ): Int {
            val cur = id++
            nodes += DiagramNode3D(cur, label, layer, shape, color, x, y, z, sx, sy, sz, showLabel)
            return cur
        }
        add("Room Floor", 0, NodeShape3D.CUBE, 6, 0f, -0.48f, 0f, 2.8f, 0.12f, 2.2f, false)
        add("Back Wall", 1, NodeShape3D.CUBE, 5, 0f, 0.18f, -1.04f, 2.8f, 1.22f, 0.12f, false)
        add("Left Wall", 1, NodeShape3D.CUBE, 5, -1.34f, 0.18f, 0f, 0.12f, 1.22f, 2.2f, false)
        add("Window", 1, NodeShape3D.CUBE, 10, 0.25f, 0.32f, -0.96f, 1.05f, 0.56f, 0.06f, true)
        add("Bed / Sofa", 1, NodeShape3D.CUBE, 1, -0.62f, -0.22f, -0.28f, 1.15f, 0.42f, 0.92f, true)
        add("Work Desk", 1, NodeShape3D.CUBE, 7, 0.72f, -0.18f, -0.58f, 0.92f, 0.46f, 0.52f, true)
        add("Table", 1, NodeShape3D.CYLINDER, 3, -0.15f, -0.26f, 0.58f, 0.62f, 0.34f, 0.62f, true)
        add("Lamp", 2, NodeShape3D.SPHERE, 3, 0.88f, 0.16f, -0.62f, 0.26f, 0.26f, 0.26f, true)
        add("Plant", 1, NodeShape3D.SPHERE, 2, -1.0f, -0.05f, 0.76f, 0.40f, 0.52f, 0.40f, true)

        val label = prompt.trim().replaceFirstChar { it.uppercase() }.take(24).ifBlank { "3D Room Design" }
        return SmartBuildResult(label, nodes, emptyList(), id, defaultYaw = 0.56f, defaultPitch = 0.42f, defaultZoom = 0.96f, isArchitectural = true)
    }

    private fun buildAppArchitecture(startId: Int): SmartBuildResult {
        var id = startId
        val nodes = mutableListOf<DiagramNode3D>()
        val edges = mutableListOf<DiagramEdge3D>()
        fun add(label: String, layer: Int, shape: NodeShape3D, color: Int, x: Float, y: Float, z: Float, sx: Float = 0.78f, sy: Float = 0.44f, sz: Float = 0.56f): Int {
            val cur = id++
            nodes += DiagramNode3D(cur, label, layer, shape, color, x, y, z, sx, sy, sz, true)
            return cur
        }
        val mobile = add("Mobile App", 0, NodeShape3D.CUBE, 0, -0.78f, 0.82f, 0.25f)
        val web = add("Web Client", 0, NodeShape3D.CUBE, 10, 0.78f, 0.82f, -0.25f)
        val gw = add("API Gateway", 1, NodeShape3D.PRISM, 1, 0f, 0.22f, 0f, 0.90f, 0.46f, 0.90f)
        val auth = add("Auth", 2, NodeShape3D.DIAMOND, 3, -0.95f, -0.32f, 0.1f, 0.62f, 0.56f, 0.62f)
        val core = add("Core Service", 2, NodeShape3D.CUBE, 4, 0f, -0.32f, 0f, 0.84f, 0.46f, 0.62f)
        val ai = add("AI Engine", 2, NodeShape3D.SPHERE, 11, 0.95f, -0.32f, -0.1f, 0.58f, 0.58f, 0.58f)
        val db = add("Database", 3, NodeShape3D.CYLINDER, 2, -0.45f, -0.92f, 0.1f, 0.74f, 0.56f, 0.74f)
        val cache = add("Cache", 3, NodeShape3D.CYLINDER, 0, 0.62f, -0.92f, -0.1f, 0.62f, 0.48f, 0.62f)

        edges += DiagramEdge3D(mobile, gw, "HTTPS")
        edges += DiagramEdge3D(web, gw, "REST")
        edges += DiagramEdge3D(gw, auth, "JWT")
        edges += DiagramEdge3D(gw, core, "route")
        edges += DiagramEdge3D(gw, ai, "prompt")
        edges += DiagramEdge3D(core, db, "SQL")
        edges += DiagramEdge3D(core, cache, "fast")

        return SmartBuildResult("3D App Architecture", nodes, edges, id, defaultYaw = 0.48f, defaultPitch = 0.28f, defaultZoom = 0.95f)
    }

    private fun buildNetworkBlueprint(startId: Int): SmartBuildResult {
        var id = startId
        val nodes = mutableListOf<DiagramNode3D>()
        val edges = mutableListOf<DiagramEdge3D>()
        fun add(label: String, layer: Int, shape: NodeShape3D, color: Int, x: Float, y: Float, z: Float, sx: Float = 0.72f, sy: Float = 0.48f, sz: Float = 0.62f): Int {
            val cur = id++
            nodes += DiagramNode3D(cur, label, layer, shape, color, x, y, z, sx, sy, sz, true)
            return cur
        }
        val net = add("Internet", 0, NodeShape3D.SPHERE, 10, 0f, 0.88f, 0f, 0.68f, 0.68f, 0.68f)
        val fw = add("Firewall", 1, NodeShape3D.DIAMOND, 8, 0f, 0.24f, 0f, 0.74f, 0.56f, 0.74f)
        val sw = add("Core Switch", 2, NodeShape3D.PRISM, 1, 0f, -0.32f, 0f, 0.86f, 0.40f, 0.86f)
        val s1 = add("Server A", 3, NodeShape3D.CUBE, 2, -0.95f, -0.86f, 0.35f, 0.60f, 0.64f, 0.52f)
        val s2 = add("Server B", 3, NodeShape3D.CUBE, 2, 0f, -0.86f, -0.45f, 0.60f, 0.64f, 0.52f)
        val nas = add("Storage", 3, NodeShape3D.CYLINDER, 3, 0.95f, -0.86f, 0.35f, 0.64f, 0.56f, 0.64f)

        edges += DiagramEdge3D(net, fw, "TLS")
        edges += DiagramEdge3D(fw, sw, "allow")
        edges += DiagramEdge3D(sw, s1, "LAN")
        edges += DiagramEdge3D(sw, s2, "LAN")
        edges += DiagramEdge3D(sw, nas, "backup")
        return SmartBuildResult("3D Network Topology", nodes, edges, id, defaultYaw = 0.55f, defaultPitch = 0.26f, defaultZoom = 0.96f)
    }

    private fun buildSolarSystem(startId: Int): SmartBuildResult {
        var id = startId
        val nodes = mutableListOf<DiagramNode3D>()
        val edges = mutableListOf<DiagramEdge3D>()
        val sun = id++
        nodes += DiagramNode3D(sun, "Sun", 0, NodeShape3D.SPHERE, 3, 0f, 0f, 0f, 0.82f, 0.82f, 0.82f, true)
        val specs = listOf(
            Triple("Mercury", 6, 0.24f),
            Triple("Venus", 8, 0.34f),
            Triple("Earth", 1, 0.40f),
            Triple("Mars", 8, 0.30f),
            Triple("Jupiter", 3, 0.62f),
            Triple("Saturn", 4, 0.52f)
        )
        specs.forEachIndexed { idx, (name, col, sz) ->
            val ang = idx * 1.05
            val r = 0.72f + idx * 0.24f
            val pid = id++
            nodes += DiagramNode3D(
                id = pid,
                label = name,
                layer = 0,
                shape = NodeShape3D.SPHERE,
                colorIndex = col,
                x = (cos(ang) * r).toFloat(),
                y = ((idx % 2) * 0.06f - 0.03f),
                z = (sin(ang) * r).toFloat(),
                scaleX = sz, scaleY = sz, scaleZ = sz,
                showLabel = true
            )
            edges += DiagramEdge3D(sun, pid, "")
        }
        return SmartBuildResult("3D Solar System", nodes, edges, id, defaultYaw = 0.45f, defaultPitch = 0.48f, defaultZoom = 0.82f)
    }

    private fun buildCarDesign(startId: Int): SmartBuildResult {
        var id = startId
        val nodes = mutableListOf<DiagramNode3D>()
        fun add(
            label: String, layer: Int, shape: NodeShape3D, color: Int,
            x: Float, y: Float, z: Float, sx: Float, sy: Float, sz: Float,
            showLabel: Boolean = true, role: PartRole3D = PartRole3D.STRUCTURE
        ): Int {
            val cur = id++
            nodes += DiagramNode3D(cur, label, layer, shape, color, x, y, z, sx, sy, sz, showLabel, role = role)
            return cur
        }
        add("Road", 0, NodeShape3D.CUBE, 6, 0f, -0.52f, 0f, 3.2f, 0.08f, 1.8f, false, PartRole3D.SITE)
        // Inner EV components (visible in Interior / X-Ray / Exploded!)
        add("Battery Pack", 1, NodeShape3D.CUBE, 2, 0f, -0.32f, 0f, 1.48f, 0.14f, 0.86f, true, PartRole3D.INTERIOR)
        add("Electric Motor", 1, NodeShape3D.CYLINDER, 3, 0.82f, -0.18f, 0f, 0.36f, 0.28f, 0.56f, true, PartRole3D.INTERIOR)
        add("Front Seat L", 1, NodeShape3D.CUBE, 7, 0.08f, -0.08f, 0.24f, 0.38f, 0.36f, 0.34f, false, PartRole3D.INTERIOR)
        add("Front Seat R", 1, NodeShape3D.CUBE, 7, 0.08f, -0.08f, -0.24f, 0.38f, 0.36f, 0.34f, false, PartRole3D.INTERIOR)
        add("Rear Bench", 1, NodeShape3D.CUBE, 7, -0.46f, -0.08f, 0f, 0.36f, 0.34f, 0.80f, true, PartRole3D.INTERIOR)
        add("Dashboard", 1, NodeShape3D.CUBE, 0, 0.42f, 0.02f, 0f, 0.22f, 0.22f, 0.84f, false, PartRole3D.INTERIOR)
        // Outer shell
        add("Body Chassis", 1, NodeShape3D.CUBE, 1, 0f, -0.14f, 0f, 2.38f, 0.42f, 1.08f, true, PartRole3D.STRUCTURE)
        add("Cabin Roof", 2, NodeShape3D.CUBE, 1, -0.12f, 0.28f, 0f, 1.28f, 0.42f, 0.94f, true, PartRole3D.ROOF)
        add("Windshield", 2, NodeShape3D.CUBE, 10, 0.50f, 0.26f, 0f, 0.14f, 0.34f, 0.86f, false, PartRole3D.DETAIL)
        add("Wheel FL", 0, NodeShape3D.CYLINDER, 6, 0.72f, -0.34f, 0.54f, 0.34f, 0.34f, 0.20f, false, PartRole3D.SITE)
        add("Wheel FR", 0, NodeShape3D.CYLINDER, 6, 0.72f, -0.34f, -0.54f, 0.34f, 0.34f, 0.20f, false, PartRole3D.SITE)
        add("Wheel RL", 0, NodeShape3D.CYLINDER, 6, -0.72f, -0.34f, 0.54f, 0.34f, 0.34f, 0.20f, false, PartRole3D.SITE)
        add("Wheel RR", 0, NodeShape3D.CYLINDER, 6, -0.72f, -0.34f, -0.54f, 0.34f, 0.34f, 0.20f, false, PartRole3D.SITE)
        add("Headlight L", 1, NodeShape3D.CUBE, 3, 1.19f, -0.08f, 0.34f, 0.06f, 0.14f, 0.24f, false, PartRole3D.DETAIL)
        add("Headlight R", 1, NodeShape3D.CUBE, 3, 1.19f, -0.08f, -0.34f, 0.06f, 0.14f, 0.24f, false, PartRole3D.DETAIL)
        return SmartBuildResult("3D Car Concept", nodes, emptyList(), id, defaultYaw = 0.62f, defaultPitch = 0.28f, defaultZoom = 0.96f, isArchitectural = true)
    }

    private fun buildFlowBlueprint(title: String, stages: List<String>, startId: Int): SmartBuildResult {
        var id = startId
        val nodes = mutableListOf<DiagramNode3D>()
        val edges = mutableListOf<DiagramEdge3D>()
        val count = stages.size.coerceAtLeast(1)
        stages.forEachIndexed { i, stage ->
            val t = if (count == 1) 0f else (i.toFloat() / (count - 1)) - 0.5f
            val nid = id++
            nodes += DiagramNode3D(
                id = nid,
                label = stage.take(20),
                layer = (i % 3),
                shape = NodeShape3D.CUBE,
                colorIndex = i % 5,
                x = t * 2.3f,
                y = t * 0.55f,
                z = if (i % 2 == 0) 0.18f else -0.18f,
                scaleX = 0.68f,
                scaleY = 0.42f,
                scaleZ = 0.58f,
                showLabel = true
            )
            if (i > 0) edges += DiagramEdge3D(nid - 1, nid, "step ${i + 1}")
        }
        return SmartBuildResult(title, nodes, edges, id, defaultYaw = 0.32f, defaultPitch = 0.28f, defaultZoom = 0.96f)
    }

    private fun buildTopicBlueprint(title: String, startId: Int): SmartBuildResult {
        var id = startId
        val nodes = mutableListOf<DiagramNode3D>()
        val edges = mutableListOf<DiagramEdge3D>()
        val hub = id++
        nodes += DiagramNode3D(hub, title, 1, NodeShape3D.CUBE, 0, 0f, 0.08f, 0f, 0.92f, 0.56f, 0.80f, true)
        val spokes = listOf("Inputs", "Structure", "Features", "Output")
        spokes.forEachIndexed { i, lbl ->
            val ang = (2.0 * PI * i / spokes.size) + 0.78
            val sid = id++
            nodes += DiagramNode3D(
                id = sid,
                label = lbl,
                layer = if (i % 2 == 0) 0 else 2,
                shape = if (i % 2 == 0) NodeShape3D.PRISM else NodeShape3D.SPHERE,
                colorIndex = (i + 1) % 5,
                x = (cos(ang) * 1.15).toFloat(),
                y = if (i % 2 == 0) -0.46f else 0.52f,
                z = (sin(ang) * 0.95).toFloat(),
                scaleX = 0.62f,
                scaleY = 0.44f,
                scaleZ = 0.62f,
                showLabel = true
            )
            edges += DiagramEdge3D(hub, sid, "")
        }
        return SmartBuildResult(title, nodes, edges, id, defaultYaw = 0.58f, defaultPitch = 0.32f, defaultZoom = 0.95f)
    }

    fun buildFromArrowLinks(source: String, startId: Int = 1): SmartBuildResult {
        val arrowRegex = Regex("""->|=>|→""")
        val byName = LinkedHashMap<String, DiagramNode3D>()
        val newEdges = mutableListOf<DiagramEdge3D>()
        var cursor = startId

        fun ensure(name: String): DiagramNode3D {
            val key = name.lowercase()
            byName[key]?.let { return it }
            val n = DiagramNode3D(
                id = cursor++,
                label = name,
                layer = 0,
                shape = NodeShape3D.CUBE,
                colorIndex = byName.size % 5,
                scaleX = 0.70f,
                scaleY = 0.46f,
                scaleZ = 0.60f
            )
            byName[key] = n
            return n
        }

        source.lines().forEach { line ->
            val clean = line.trim()
            if (clean.isEmpty() || clean.startsWith("#")) return@forEach
            val edgeLabel = clean.substringAfter(" : ", "").trim()
            val body = clean.substringBefore(" : ").trim()
            val parts = body.split(arrowRegex).map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.isEmpty()) return@forEach
            val created = parts.map { ensure(it) }
            for (i in 0 until created.lastIndex) {
                if (created[i].id != created[i + 1].id) {
                    val lbl = if (i == created.lastIndex - 1) edgeLabel else ""
                    newEdges += DiagramEdge3D(created[i].id, created[i + 1].id, lbl)
                }
            }
        }

        val list = byName.values.toMutableList()
        val edges = newEdges.distinctBy { it.fromId to it.toId }
        val layerById = list.associate { it.id to 0 }.toMutableMap()
        repeat(list.size) {
            edges.forEach { e ->
                val fl = layerById[e.fromId] ?: 0
                val tl = layerById[e.toId] ?: 0
                if (tl <= fl && fl < 4) layerById[e.toId] = fl + 1
            }
        }
        val arranged = autoArrange(list.map { it.copy(layer = layerById[it.id] ?: 0) })
        return SmartBuildResult(
            title = "3D Connected Diagram",
            nodes = arranged,
            edges = edges,
            nextId = cursor,
            defaultYaw = 0.48f,
            defaultPitch = 0.30f,
            defaultZoom = 0.96f
        )
    }

    fun autoArrange(nodes: List<DiagramNode3D>): List<DiagramNode3D> {
        if (nodes.isEmpty()) return nodes
        val grouped = nodes.groupBy { it.layer }
        val maxLayer = (nodes.maxOfOrNull { it.layer } ?: 0).coerceAtLeast(0)
        return nodes.map { n ->
            val group = grouped[n.layer].orEmpty()
            val pos = group.indexOfFirst { it.id == n.id }.coerceAtLeast(0)
            val count = group.size.coerceAtLeast(1)
            val y = if (maxLayer == 0) 0f else ((n.layer.toFloat() / maxLayer) - 0.5f) * 1.45f
            if (count == 1) {
                n.copy(x = 0f, y = y, z = 0f)
            } else {
                val angle = (2.0 * PI * pos.toDouble()) / count + n.layer * 0.55
                val radius = 1.05f
                n.copy(
                    x = (cos(angle) * radius).toFloat().coerceIn(-1.6f, 1.6f),
                    y = y,
                    z = (sin(angle) * radius).toFloat().coerceIn(-1.6f, 1.6f)
                )
            }
        }
    }

    fun exportToLinksText(nodes: List<DiagramNode3D>, edges: List<DiagramEdge3D>): String {
        val byId = nodes.associateBy { it.id }
        val lines = mutableListOf<String>()
        val linkedIds = mutableSetOf<Int>()
        edges.forEach { e ->
            val from = byId[e.fromId]?.label ?: return@forEach
            val to = byId[e.toId]?.label ?: return@forEach
            linkedIds += e.fromId
            linkedIds += e.toId
            lines += if (e.label.isNotBlank()) "$from -> $to : ${e.label}" else "$from -> $to"
        }
        nodes.filter { it.id !in linkedIds && it.showLabel }.forEach { n ->
            lines += n.label
        }
        return lines.joinToString("\n")
    }

    fun exportToJson(title: String, nodes: List<DiagramNode3D>, edges: List<DiagramEdge3D>): String {
        val root = JSONObject()
        root.put("title", title)
        root.put("generator", "RAVAN 3D Studio")
        val nArr = JSONArray()
        nodes.forEach { n ->
            nArr.put(JSONObject().apply {
                put("id", n.id)
                put("label", n.label)
                put("shape", n.shape.name)
                put("layer", n.layer)
                put("colorIndex", n.colorIndex)
                put("x", n.x.toDouble())
                put("y", n.y.toDouble())
                put("z", n.z.toDouble())
                put("scaleX", n.scaleX.toDouble())
                put("scaleY", n.scaleY.toDouble())
                put("scaleZ", n.scaleZ.toDouble())
            })
        }
        root.put("nodes", nArr)
        val eArr = JSONArray()
        edges.forEach { e ->
            eArr.put(JSONObject().apply {
                put("fromId", e.fromId)
                put("toId", e.toId)
                put("label", e.label)
            })
        }
        root.put("edges", eArr)
        return root.toString(2)
    }
}
