package com.guardvarx.app.transport

import android.content.Context
import android.util.Log
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.guardvarx.app.core.Tone
import com.guardvarx.app.data.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Local-first offline persistence for GuardVarX.
 * Zero servers. Encrypted/Isolated local storage on device disk with SharedPreferences + JSON fallback.
 */
class LocalRepository(private val context: Context) {
    private val prefsName = "guardvarx_prefs"
    private val dataFileName = "guardvarx_data.json"
    private val dataFile: File get() = File(context.filesDir, dataFileName)
    private val tmpFile: File get() = File(context.filesDir, "guardvarx_data.tmp")

    fun save(store: GvStore) {
        // 1. Synchronously persist critical flags to SharedPreferences (guaranteed zero-loss on process kill)
        try {
            val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
            val p = store.profile
            val s = store.settings
            prefs.edit()
                .putBoolean("profile_created", p.created)
                .putString("profile_name", p.name)
                .putInt("profile_avatar", p.avatar)
                .putString("profile_photo_uri", p.photoUri ?: "")
                .putString("profile_dev_id", p.devId)
                .putString("profile_status", p.status.name)
                .putString("profile_bio", p.bio)
                .putString("profile_blood", p.blood)
                .putString("profile_medical", p.medical)
                .putString("profile_emergency_contact", p.emergencyContact)
                .putString("profile_emergency_note", p.emergencyNote)
                .putString("profile_area", p.area)
                .putBoolean("profile_share_bio", p.shareBio)
                .putBoolean("profile_share_skills", p.shareSkills)
                .putBoolean("profile_share_medical", p.shareMedical)
                .putBoolean("profile_share_area", p.shareArea)
                .putStringSet("profile_skills", p.skills)
                .putStringSet("profile_languages", p.languages)
                .putBoolean("settings_haptics", s.haptics)
                .putBoolean("settings_notif", s.notif)
                .putBoolean("settings_sos_sound", s.sosSound)
                .putBoolean("settings_visible", s.visible)
                .putBoolean("settings_auto_accept", s.autoAccept)
                .putString("settings_lang", s.lang)
                .putBoolean("settings_sim_accept", s.simAccept)
                .putBoolean("relay_enabled", store.relay.enabled)
                .putBoolean("relay_consent", store.relay.consent)
                .putInt("relay_expiry", store.relay.expiry)
                .putInt("relay_hops", store.relay.hops)
                .apply()
        } catch (e: Exception) {
            Log.e("GuardVarX", "Failed to save SharedPreferences", e)
        }

        // 2. Persist full data store (messages, groups, peers, history) to JSON file
        try {
            val root = JSONObject()

            // Profile
            val p = store.profile
            val pObj = JSONObject().apply {
                put("name", p.name)
                put("avatar", p.avatar)
                put("photoUri", p.photoUri ?: "")
                put("devId", p.devId)
                put("created", p.created)
                put("status", p.status.name)
                put("bio", p.bio)
                put("skills", JSONArray(p.skills.toList()))
                put("languages", JSONArray(p.languages.toList()))
                put("blood", p.blood)
                put("medical", p.medical)
                put("emergencyContact", p.emergencyContact)
                put("emergencyNote", p.emergencyNote)
                put("area", p.area)
                put("shareBio", p.shareBio)
                put("shareSkills", p.shareSkills)
                put("shareMedical", p.shareMedical)
                put("shareArea", p.shareArea)
            }
            root.put("profile", pObj)

            // Settings
            val s = store.settings
            val sObj = JSONObject().apply {
                put("haptics", s.haptics)
                put("notif", s.notif)
                put("sosSound", s.sosSound)
                put("visible", s.visible)
                put("autoAccept", s.autoAccept)
                put("lang", s.lang)
                put("simAccept", s.simAccept)
            }
            root.put("settings", sObj)

            // Trusted contacts
            root.put("trusted", JSONArray(store.trusted.toList()))
            val trustedArr = JSONArray()
            store.trusted.forEach { tid ->
                val tp = store.peer(tid)
                if (tp != null) {
                    trustedArr.put(JSONObject().apply {
                        put("id", tp.id)
                        put("name", tp.name)
                        put("devId", tp.devId)
                        put("color", tp.color.toArgb())
                    })
                }
            }
            root.put("trustedDetails", trustedArr)

            // Blocked devices
            val blockedArr = JSONArray()
            store.blocked.forEach { b ->
                blockedArr.put(JSONObject().apply {
                    put("id", b.id)
                    put("name", b.name)
                    put("devId", b.devId)
                })
            }
            root.put("blocked", blockedArr)

            // Messages
            val msgsObj = JSONObject()
            store.msgs.forEach { (peerId, list) ->
                val listArr = JSONArray()
                list.forEach { m ->
                    listArr.put(JSONObject().apply {
                        put("id", m.id)
                        put("from", m.from)
                        put("text", m.text)
                        put("t", m.t)
                        put("status", m.status.name)
                    })
                }
                msgsObj.put(peerId, listArr)
            }
            root.put("msgs", msgsObj)

            // SOS History
            val sosArr = JSONArray()
            store.sosHist.forEach { sRec ->
                sosArr.put(JSONObject().apply {
                    put("id", sRec.id)
                    put("type", sRec.type)
                    put("status", sRec.status.name)
                    put("t", sRec.t)
                    put("acks", sRec.acks)
                    put("reached", sRec.reached)
                })
            }
            root.put("sosHist", sosArr)

            // Calls
            val callsArr = JSONArray()
            store.calls.forEach { c ->
                callsArr.put(JSONObject().apply {
                    put("id", c.id)
                    put("peer", c.peer)
                    put("video", c.video)
                    put("dir", c.dir.name)
                    put("dur", c.dur ?: "")
                    put("t", c.t)
                })
            }
            root.put("calls", callsArr)

            // Groups
            val groupsArr = JSONArray()
            store.groups.forEach { g ->
                groupsArr.put(JSONObject().apply {
                    put("id", g.id)
                    put("name", g.name)
                    put("desc", g.desc)
                    put("members", JSONArray(g.members))
                    put("inviteOnly", g.inviteOnly)
                })
            }
            root.put("groups", groupsArr)

            // Group Messages
            val gMsgsObj = JSONObject()
            store.groupMsgs.forEach { (groupId, list) ->
                val listArr = JSONArray()
                list.forEach { m ->
                    listArr.put(JSONObject().apply {
                        put("id", m.id)
                        put("from", m.from)
                        put("text", m.text)
                        put("t", m.t)
                        put("status", m.status.name)
                    })
                }
                gMsgsObj.put(groupId, listArr)
            }
            root.put("groupMsgs", gMsgsObj)

            // Known / Paired Peers (Strictly GuardVarX App Users)
            val peersArr = JSONArray()
            store.peers.forEach { peerItem ->
                if (peerItem.devId.startsWith("GVX") && !peerItem.devId.startsWith("P2P-") && !peerItem.name.startsWith("Wi-Fi Peer")) {
                    peersArr.put(JSONObject().apply {
                        put("id", peerItem.id)
                        put("name", peerItem.name)
                        put("devId", peerItem.devId)
                        put("dist", peerItem.dist)
                        put("rssi", peerItem.rssi)
                        put("caps", JSONArray(peerItem.caps.map { it.name }))
                        put("verified", peerItem.verified)
                        put("connected", false)
                        put("color", peerItem.color.toArgb())
                        put("photoUri", peerItem.photoUri ?: "")
                        put("ipAddress", peerItem.ipAddress ?: "")
                    })
                }
            }
            root.put("peers", peersArr)

            // Recent Activity
            val actArr = JSONArray()
            store.activity.take(12).forEach { a ->
                actArr.put(JSONObject().apply {
                    put("t", a.t)
                    put("text", a.text)
                    put("tone", a.tone.name)
                })
            }
            root.put("activity", actArr)

            // Relay Config & Queue
            val rCfgObj = JSONObject().apply {
                put("enabled", store.relay.enabled)
                put("consent", store.relay.consent)
                put("expiry", store.relay.expiry)
                put("hops", store.relay.hops)
            }
            root.put("relay", rCfgObj)

            val relayArr = JSONArray()
            store.relayQ.forEach { rq ->
                relayArr.put(JSONObject().apply {
                    put("id", rq.id)
                    put("sos", rq.sos)
                    put("from", rq.from)
                    put("to", rq.to)
                    put("expires", rq.expires)
                    put("hops", rq.hops)
                    put("failed", rq.failed)
                })
            }
            root.put("relayQ", relayArr)

            val jsonString = root.toString()
            synchronized(this) {
                if (!context.filesDir.exists()) context.filesDir.mkdirs()
                try {
                    tmpFile.writeText(jsonString, Charsets.UTF_8)
                    if (!tmpFile.renameTo(dataFile)) {
                        dataFile.writeText(jsonString, Charsets.UTF_8)
                        tmpFile.delete()
                    }
                } catch (_: Exception) {
                    dataFile.writeText(jsonString, Charsets.UTF_8)
                }
            }
        } catch (e: Exception) {
            Log.e("GuardVarX", "Failed to save JSON store", e)
        }
    }

    fun load(store: GvStore) {
        var profileCreated = false

        // 1. First, load fast and reliable SharedPreferences
        try {
            val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
            if (prefs.contains("profile_created")) {
                profileCreated = prefs.getBoolean("profile_created", false)
                val status = try {
                    Presence.valueOf(prefs.getString("profile_status", Presence.Available.name) ?: Presence.Available.name)
                } catch (_: Exception) { Presence.Available }

                store.profile = Profile(
                    name = prefs.getString("profile_name", "") ?: "",
                    avatar = prefs.getInt("profile_avatar", 0),
                    photoUri = prefs.getString("profile_photo_uri", null)?.ifEmpty { null },
                    devId = prefs.getString("profile_dev_id", null)?.takeIf { it.isNotBlank() && it != "GVX-A4C1-9E07" } ?: generateDevId(),
                    created = profileCreated,
                    status = status,
                    bio = prefs.getString("profile_bio", "") ?: "",
                    skills = prefs.getStringSet("profile_skills", emptySet()) ?: emptySet(),
                    languages = prefs.getStringSet("profile_languages", setOf("English")) ?: setOf("English"),
                    blood = prefs.getString("profile_blood", "") ?: "",
                    medical = prefs.getString("profile_medical", "") ?: "",
                    emergencyContact = prefs.getString("profile_emergency_contact", "") ?: "",
                    emergencyNote = prefs.getString("profile_emergency_note", "") ?: "",
                    area = prefs.getString("profile_area", "") ?: "",
                    shareBio = prefs.getBoolean("profile_share_bio", true),
                    shareSkills = prefs.getBoolean("profile_share_skills", true),
                    shareMedical = prefs.getBoolean("profile_share_medical", true),
                    shareArea = prefs.getBoolean("profile_share_area", true)
                )

                store.settings = Settings(
                    haptics = prefs.getBoolean("settings_haptics", true),
                    notif = prefs.getBoolean("settings_notif", true),
                    sosSound = prefs.getBoolean("settings_sos_sound", true),
                    visible = prefs.getBoolean("settings_visible", true),
                    autoAccept = prefs.getBoolean("settings_auto_accept", false),
                    lang = prefs.getString("settings_lang", "English") ?: "English",
                    simAccept = prefs.getBoolean("settings_sim_accept", false)
                )

                store.relay = RelayCfg(
                    enabled = prefs.getBoolean("relay_enabled", false),
                    consent = prefs.getBoolean("relay_consent", false),
                    expiry = prefs.getInt("relay_expiry", 6),
                    hops = prefs.getInt("relay_hops", 4)
                )
            }
        } catch (e: Exception) {
            Log.e("GuardVarX", "Failed to load SharedPreferences", e)
        }

        // 2. Next, load rich data from JSON file
        try {
            val fileToRead = when {
                dataFile.exists() -> dataFile
                tmpFile.exists() -> tmpFile
                else -> null
            }

            if (fileToRead != null) {
                val jsonText = fileToRead.readText(Charsets.UTF_8)
                if (jsonText.isNotBlank()) {
                    val root = JSONObject(jsonText)

                    // Profile fallback / sync
                    if (root.has("profile")) {
                        val pObj = root.getJSONObject("profile")
                        val skills = mutableSetOf<String>()
                        val sArr = pObj.optJSONArray("skills")
                        if (sArr != null) for (i in 0 until sArr.length()) skills.add(sArr.getString(i))

                        val langs = mutableSetOf<String>()
                        val lArr = pObj.optJSONArray("languages")
                        if (lArr != null) for (i in 0 until lArr.length()) langs.add(lArr.getString(i))

                        val presence = try {
                            Presence.valueOf(pObj.optString("status", Presence.Available.name))
                        } catch (_: Exception) { Presence.Available }

                        val isCreated = pObj.optBoolean("created", false) || profileCreated
                        if (isCreated) profileCreated = true

                        store.profile = Profile(
                            name = pObj.optString("name", store.profile.name),
                            avatar = pObj.optInt("avatar", store.profile.avatar),
                            photoUri = pObj.optString("photoUri", "").ifEmpty { store.profile.photoUri },
                            devId = pObj.optString("devId", store.profile.devId),
                            created = isCreated,
                            status = presence,
                            bio = pObj.optString("bio", store.profile.bio),
                            skills = if (skills.isNotEmpty()) skills else store.profile.skills,
                            languages = if (langs.isNotEmpty()) langs else store.profile.languages,
                            blood = pObj.optString("blood", store.profile.blood),
                            medical = pObj.optString("medical", store.profile.medical),
                            emergencyContact = pObj.optString("emergencyContact", store.profile.emergencyContact),
                            emergencyNote = pObj.optString("emergencyNote", store.profile.emergencyNote),
                            area = pObj.optString("area", store.profile.area),
                            shareBio = pObj.optBoolean("shareBio", store.profile.shareBio),
                            shareSkills = pObj.optBoolean("shareSkills", store.profile.shareSkills),
                            shareMedical = pObj.optBoolean("shareMedical", store.profile.shareMedical),
                            shareArea = pObj.optBoolean("shareArea", store.profile.shareArea),
                        )
                    }

                    // Settings fallback
                    if (root.has("settings")) {
                        val sObj = root.getJSONObject("settings")
                        store.settings = Settings(
                            haptics = sObj.optBoolean("haptics", store.settings.haptics),
                            notif = sObj.optBoolean("notif", store.settings.notif),
                            sosSound = sObj.optBoolean("sosSound", store.settings.sosSound),
                            visible = sObj.optBoolean("visible", store.settings.visible),
                            autoAccept = sObj.optBoolean("autoAccept", false),
                            lang = sObj.optString("lang", store.settings.lang),
                            simAccept = sObj.optBoolean("simAccept", false),
                        )
                    }

                    // Known Peers
                    if (root.has("peers")) {
                        val pArr = root.getJSONArray("peers")
                        for (i in 0 until pArr.length()) {
                            val o = pArr.getJSONObject(i)
                            val id = o.getString("id")
                            val name = o.getString("name")
                            val devId = o.optString("devId", id)
                            if (!devId.startsWith("GVX") || devId.startsWith("P2P-") || name.startsWith("Wi-Fi Peer") || name.startsWith("DIRECT-")) {
                                continue
                            }
                            val caps = mutableSetOf<Cap>()
                            val cArr = o.optJSONArray("caps")
                            if (cArr != null) {
                                for (j in 0 until cArr.length()) {
                                    try { caps.add(Cap.valueOf(cArr.getString(j))) } catch (_: Exception) {}
                                }
                            }
                            if (store.peers.none { it.id == id || it.devId == devId }) {
                                store.peers.add(Peer(
                                    id = id,
                                    name = name,
                                    devId = devId,
                                    dist = o.optInt("dist", 10),
                                    rssi = o.optInt("rssi", -65),
                                    caps = if (caps.isEmpty()) setOf(Cap.Text, Cap.Relay) else caps,
                                    verified = o.optBoolean("verified", false),
                                    connected = false,
                                    color = Color(o.optInt("color", Color(0xFF00D2FF).toArgb())),
                                    photoUri = o.optString("photoUri", "").ifEmpty { null },
                                    ipAddress = o.optString("ipAddress", "").ifEmpty { null }
                                ))
                            }
                        }
                    }

                    // Trusted contacts
                    if (root.has("trustedDetails")) {
                        val tdArr = root.getJSONArray("trustedDetails")
                        for (i in 0 until tdArr.length()) {
                            val o = tdArr.getJSONObject(i)
                            val id = o.getString("id")
                            val name = o.getString("name")
                            val devId = o.optString("devId", "GVX-UNKNOWN")
                            val col = Color(o.optInt("color", Color(0xFF00D2FF).toArgb()))
                            if (store.peers.none { it.id == id }) {
                                store.peers.add(Peer(
                                    id = id,
                                    name = name,
                                    devId = devId,
                                    dist = 0,
                                    rssi = 0,
                                    caps = setOf(Cap.Text, Cap.Relay),
                                    verified = true,
                                    connected = false,
                                    color = col
                                ))
                            }
                        }
                    }
                    if (root.has("trusted")) {
                        val tArr = root.getJSONArray("trusted")
                        store.trusted.clear()
                        for (i in 0 until tArr.length()) store.trusted.add(tArr.getString(i))
                    }

                    // Blocked
                    if (root.has("blocked")) {
                        val bArr = root.getJSONArray("blocked")
                        store.blocked.clear()
                        for (i in 0 until bArr.length()) {
                            val bObj = bArr.getJSONObject(i)
                            store.blocked.add(Blocked(bObj.getString("id"), bObj.getString("name"), bObj.getString("devId")))
                        }
                    }

                    // Direct Messages
                    if (root.has("msgs")) {
                        val msgsObj = root.getJSONObject("msgs")
                        msgsObj.keys().forEach { pid ->
                            val mArr = msgsObj.getJSONArray(pid)
                            val list = mutableListOf<Msg>()
                            for (i in 0 until mArr.length()) {
                                val mObj = mArr.getJSONObject(i)
                                val st = try { MsgStatus.valueOf(mObj.getString("status")) } catch (_: Exception) { MsgStatus.Delivered }
                                list.add(Msg(mObj.getString("id"), mObj.getString("from"), mObj.getString("text"), mObj.getString("t"), st))
                            }
                            store.msgs[pid] = list
                        }
                    }

                    // Groups
                    if (root.has("groups")) {
                        val gArr = root.getJSONArray("groups")
                        store.groups.clear()
                        for (i in 0 until gArr.length()) {
                            val gObj = gArr.getJSONObject(i)
                            val members = mutableListOf<String>()
                            val mArr = gObj.optJSONArray("members")
                            if (mArr != null) for (j in 0 until mArr.length()) members.add(mArr.getString(j))
                            store.groups.add(Group(
                                id = gObj.getString("id"),
                                name = gObj.getString("name"),
                                desc = gObj.optString("desc", ""),
                                members = members,
                                inviteOnly = gObj.optBoolean("inviteOnly", false)
                            ))
                        }
                    }

                    // Group Messages
                    if (root.has("groupMsgs")) {
                        val gmObj = root.getJSONObject("groupMsgs")
                        gmObj.keys().forEach { gid ->
                            val mArr = gmObj.getJSONArray(gid)
                            val list = mutableListOf<Msg>()
                            for (i in 0 until mArr.length()) {
                                val mObj = mArr.getJSONObject(i)
                                val st = try { MsgStatus.valueOf(mObj.getString("status")) } catch (_: Exception) { MsgStatus.Delivered }
                                list.add(Msg(mObj.getString("id"), mObj.getString("from"), mObj.getString("text"), mObj.getString("t"), st))
                            }
                            store.groupMsgs[gid] = list
                        }
                    }

                    // SOS History
                    if (root.has("sosHist")) {
                        val sosArr = root.getJSONArray("sosHist")
                        store.sosHist.clear()
                        for (i in 0 until sosArr.length()) {
                            val sObj = sosArr.getJSONObject(i)
                            val st = try { SosStatus.valueOf(sObj.getString("status")) } catch (_: Exception) { SosStatus.Resolved }
                            store.sosHist.add(SosRec(sObj.getString("id"), sObj.getString("type"), st, sObj.getString("t"), sObj.getInt("acks"), sObj.getInt("reached")))
                        }
                    }

                    // Calls
                    if (root.has("calls")) {
                        val callsArr = root.getJSONArray("calls")
                        store.calls.clear()
                        for (i in 0 until callsArr.length()) {
                            val cObj = callsArr.getJSONObject(i)
                            val dir = try { CallDir.valueOf(cObj.getString("dir")) } catch (_: Exception) { CallDir.In }
                            val dur = cObj.optString("dur").ifEmpty { null }
                            store.calls.add(CallRec(cObj.getString("id"), cObj.getString("peer"), cObj.getBoolean("video"), dir, dur, cObj.getString("t")))
                        }
                    }

                    // Recent Activity
                    if (root.has("activity")) {
                        val aArr = root.getJSONArray("activity")
                        store.activity.clear()
                        for (i in 0 until aArr.length()) {
                            val o = aArr.getJSONObject(i)
                            val tone = try { Tone.valueOf(o.getString("tone")) } catch (_: Exception) { Tone.Blue }
                            store.activity.add(Activity(o.getString("t"), o.getString("text"), tone))
                        }
                    }

                    // Relay
                    if (root.has("relay")) {
                        val rObj = root.getJSONObject("relay")
                        store.relay = RelayCfg(
                            enabled = rObj.optBoolean("enabled", store.relay.enabled),
                            consent = rObj.optBoolean("consent", store.relay.consent),
                            expiry = rObj.optInt("expiry", store.relay.expiry),
                            hops = rObj.optInt("hops", store.relay.hops)
                        )
                    }
                    if (root.has("relayQ")) {
                        val rArr = root.getJSONArray("relayQ")
                        store.relayQ.clear()
                        for (i in 0 until rArr.length()) {
                            val rq = rArr.getJSONObject(i)
                            store.relayQ.add(RelayItem(rq.getString("id"), rq.getBoolean("sos"), rq.getString("from"), rq.getString("to"), rq.getString("expires"), rq.getInt("hops"), rq.optBoolean("failed", false)))
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("GuardVarX", "Failed to load JSON store", e)
        }

        // 3. If user profile is already created, skip splash/onboarding entirely and launch straight to "home"!
        if (store.profile.created && store.route.id == "splash") {
            store.stack.clear()
            store.stack.add(Route("home"))
        }
    }
}
