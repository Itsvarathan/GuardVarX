package com.guardvarx.app.data

import androidx.compose.ui.graphics.Color

enum class Cap { Text, Voice, Video, Relay }

data class Peer(
    val id: String, val name: String, val devId: String, val dist: Int, val rssi: Int,
    val caps: Set<Cap>, val verified: Boolean, val connected: Boolean, val color: Color,
    val photoUri: String? = null,
    val ipAddress: String? = null,
)

enum class MsgStatus { Queued, Sending, Sent, Delivered, Read, Failed }
data class Msg(val id: String, val from: String, val text: String, val t: String, val status: MsgStatus)

data class Group(val id: String, val name: String, val desc: String, val members: List<String>, val inviteOnly: Boolean)

enum class CallDir { In, Out, Missed, Rejected, Failed }
data class CallRec(val id: String, val peer: String, val video: Boolean, val dir: CallDir, val dur: String?, val t: String)

enum class SosStatus { Resolved, Cancelled, Partial, Failed }
data class SosRec(val id: String, val type: String, val status: SosStatus, val t: String, val acks: Int, val reached: Int)

enum class Perm { Granted, Denied, Permanent, Unknown }

data class RelayItem(val id: String, val sos: Boolean, val from: String, val to: String, val expires: String, val hops: Int, val failed: Boolean)

data class Activity(val t: String, val text: String, val tone: com.guardvarx.app.core.Tone)

data class Blocked(val id: String, val name: String, val devId: String)

enum class Presence(val label: String, val sub: String) {
    Available("Available", "Open to messages"),
    Helping("Helping others", "Volunteering nearby"),
    NeedHelp("Need help", "Not an SOS"),
    Busy("Busy", "Urgent only"),
}

fun generateDevId(): String = "GVX-" + (0x1000..0xFFFF).random().toString(16).uppercase() + "-" + (0x1000..0xFFFF).random().toString(16).uppercase()

data class Profile(
    val name: String = "Ur Guard", val avatar: Int = 0, val photoUri: String? = null, val devId: String = generateDevId(), val created: Boolean = false,
    val status: Presence = Presence.Available, val bio: String = "", val skills: Set<String> = emptySet(),
    val languages: Set<String> = setOf("English"), val blood: String = "", val medical: String = "",
    val emergencyContact: String = "", val emergencyNote: String = "", val area: String = "",
    val shareBio: Boolean = true, val shareSkills: Boolean = true, val shareMedical: Boolean = true, val shareArea: Boolean = true,
)

data class RelayCfg(val enabled: Boolean = false, val consent: Boolean = false, val expiry: Int = 6, val hops: Int = 4)
data class Walk(val active: Boolean = false, val dest: String = "", val mins: Int = 30, val interval: Int = 10, val missed: Boolean = false)
data class Settings(
    val haptics: Boolean = true, val notif: Boolean = true, val sosSound: Boolean = true, val visible: Boolean = true,
    val autoAccept: Boolean = false, val lang: String = "English", val simAccept: Boolean = false,
)

val AVATAR_COLORS = listOf(Color(0xFFFF2E51), Color(0xFF287BFF), Color(0xFF00D2FF), Color(0xFF00F59B), Color(0xFFA855F7))
