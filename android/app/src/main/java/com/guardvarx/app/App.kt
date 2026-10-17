package com.guardvarx.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.guardvarx.app.core.GV
import com.guardvarx.app.core.GVType
import com.guardvarx.app.core.GvBottomNav
import com.guardvarx.app.data.GvStore
import com.guardvarx.app.data.Route
import com.guardvarx.app.ui.screens.*
import kotlinx.coroutines.launch

private val MAIN_TABS = listOf("home", "nearby", "community", "profile")
private val TAB_ROOTS = setOf("home", "nearby", "community", "profile", "conversations", "safety", "network", "map", "connectivity")

@Composable
fun GuardVarXApp(s: GvStore = viewModel()) {
    val route = s.route
    val pagerState = rememberPagerState(initialPage = 0) { MAIN_TABS.size }
    val coroutineScope = rememberCoroutineScope()

    BackHandler(enabled = s.overlay != null || s.stack.size > 1) { if (s.overlay != null) s.close() else s.back() }

    // When user swipes between tabs with finger gesture, sync the active route
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { settledIndex ->
            if (settledIndex in MAIN_TABS.indices) {
                val targetTab = MAIN_TABS[settledIndex]
                if (s.route.id in MAIN_TABS && s.route.id != targetTab) {
                    s.tab(targetTab)
                }
            }
        }
    }

    // When route is changed (e.g. from tab click or code), jump directly without intermediate swiping
    LaunchedEffect(route.id) {
        if (route.id in MAIN_TABS) {
            val targetIndex = MAIN_TABS.indexOf(route.id)
            if (targetIndex >= 0 && pagerState.currentPage != targetIndex) {
                pagerState.scrollToPage(targetIndex)
            }
        }
    }

    Box(Modifier.fillMaxSize().background(GV.Bg).systemBarsPadding().imePadding()) {
        if (route.id in MAIN_TABS) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                Column(Modifier.fillMaxSize()) {
                    when (MAIN_TABS[page]) {
                        "home" -> Home(s)
                        "nearby" -> Nearby(s)
                        "community" -> Community(s)
                        "profile" -> ProfileScreen(s)
                    }
                }
            }
        } else {
            AnimatedContent(targetState = route, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "route") { r ->
                Column(Modifier.fillMaxSize()) { Screen(s, r) }
            }
        }

        if (route.id in TAB_ROOTS) {
            val active = if (route.id in MAIN_TABS) {
                MAIN_TABS[pagerState.currentPage]
            } else {
                s.stack.lastOrNull { it.id in MAIN_TABS }?.id ?: "home"
            }
            Box(Modifier.align(Alignment.BottomCenter)) {
                GvBottomNav(active, onTab = { tabId ->
                    val targetIndex = MAIN_TABS.indexOf(tabId)
                    if (targetIndex >= 0) {
                        coroutineScope.launch {
                            pagerState.scrollToPage(targetIndex) // Direct jump without scrolling animation across intermediate tabs!
                        }
                    }
                    s.tab(tabId)
                }) { s.go("sos") }
            }
        }
        s.overlay?.let { o ->
            when (o.id) {
                "incomingReq" -> IncomingRequest(s)
                "sosIncoming" -> SosIncoming(s)
            }
        }
        s.toast?.let { t ->
            Row(
                Modifier.align(Alignment.TopCenter).padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(12.dp)).background(GV.Surface2)
                    .border(1.dp, t.tone.color.copy(alpha = 0.5f), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(t.text, style = GVType.Body.copy(fontSize = 12.sp), modifier = Modifier.weight(1f, fill = false))
                if (t.actionLabel != null) Text(t.actionLabel, color = t.tone.color, fontWeight = FontWeight.SemiBold, fontSize = 12.sp,
                    modifier = Modifier.padding(start = 10.dp).clickable { t.action?.invoke(); s.toast = null })
            }
        }
    }
}

/** Route key → screen. Keys match src/gv/registry.tsx in the React prototype. */
@Composable
fun Screen(s: GvStore, r: Route) {
    val id = r["id"] ?: ""
    when (r.id) {
        // 03 Onboarding (GV-01..07)
        "splash" -> Splash(s)
        "ob1" -> OnboardingFlow(s, 0)
        "ob2" -> OnboardingFlow(s, 1)
        "ob3" -> OnboardingFlow(s, 2)
        "perms" -> Permissions(s)
        "profileSetup" -> ProfileSetup(s)
        "profileConfirm" -> ProfileConfirm(s)
        // 04 Home (GV-08..11, 49b)
        "home" -> Home(s)
        "connectivity" -> Connectivity(s)
        "network" -> NetworkOverview(s)
        "map" -> SafetyMap(s)
        "safety" -> SafetyHub(s)
        // 05 Nearby (GV-12..17; GV-14 is an overlay)
        "nearby" -> Nearby(s)
        "device" -> DeviceDetails(s, id)
        "incomingReq" -> { Home(s); IncomingRequest(s) }
        "outgoing" -> Outgoing(s, id)
        "pairing" -> Pairing(s, id)
        "connection" -> ConnectionDetails(s, id)
        // 06 Messaging (GV-18..24; 21/22 are sheets inside Chat)
        "conversations" -> Conversations(s)
        "newConv" -> NewConversation(s)
        "chat" -> Chat(s, id)
        "msgActions" -> if (id.isNotEmpty()) Chat(s, id, initialSheet = "actions") else Home(s)
        "attach" -> if (id.isNotEmpty()) Chat(s, id, initialSheet = "attach") else Home(s)
        "msgSearch" -> MessageSearch(s)
        "convInfo" -> ConversationInfo(s, id)
        // 07 Calls (GV-25..31)
        "callOut" -> CallOutgoing(s, id, video = r["kind"] == "video")
        "callIn" -> if (id.isNotEmpty()) CallIncoming(s, id, video = r["kind"] == "video") else Home(s)
        "callActive" -> CallActive(s, id, r["dir"])
        "videoOut" -> CallOutgoing(s, id, video = true)
        "videoIn" -> if (id.isNotEmpty()) CallIncoming(s, id, video = true) else Home(s)
        "videoActive" -> VideoActive(s, id)
        "callHistory" -> CallHistory(s)
        // 08 SOS (GV-32..38)
        "sos" -> SosMain(s)
        "sosType" -> SosType(s)
        "sosConfirm" -> SosConfirm(s)
        "sosActive" -> SosActive(s)
        "sosResults" -> SosResults(s, r["status"] ?: "resolved")
        "sosIncoming" -> SosIncoming(s)
        "sosHistory" -> SosHistory(s)
        // 09 Community (GV-39..45)
        "community" -> Community(s)
        "createGroup" -> CreateGroup(s)
        "groupDetails" -> GroupDetails(s, id)
        "groupChat" -> GroupChat(s, id)
        "relay" -> Relay(s)
        "relayQueue" -> RelayQueue(s)
        "member" -> Member(s, id)
        // 10 Safety (GV-46..49)
        "trusted" -> Trusted(s)
        "safewalk" -> SafeWalk(s)
        "checkin" -> CheckIn(s)
        "blocked" -> BlockedDevices(s)
        // 11 Profile (GV-50..57)
        "profile" -> ProfileScreen(s)
        "editProfile" -> EditProfile(s)
        "privacy" -> Privacy(s)
        "permissions" -> PermissionsScreen(s)
        "storage" -> Storage(s)
        "settings" -> AppSettings(s)
        "diagnostics" -> Diagnostics(s)
        "about" -> About(s)
        else -> Text("Unknown route ${r.id}", color = GV.Red)
    }
}
