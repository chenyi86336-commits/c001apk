package com.zailinn.c001apk.wear

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.TimeText
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.currentBackStackEntryAsState
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController

@Composable
fun WearApp(container: WearContainer) {
    val settings by container.settings.collectAsState()
    val pendingCaptcha by container.captcha.pending.collectAsState()
    val navController = rememberSwipeDismissableNavController()
    val currentEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentEntry?.destination?.route.orEmpty()
    val hideTimeText = pendingCaptcha != null || currentRoute.startsWith("gallery/")

    WearC001apkTheme(settings = settings) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            AppScaffold(
                timeText = {
                    if (!hideTimeText) TimeText()
                },
            ) {
                SwipeDismissableNavHost(
                    navController = navController,
                    startDestination = WearRoutes.HOME,
                ) {
                    composable(WearRoutes.HOME) {
                        WearHomeScreen(
                            container = container,
                            onOpenFeed = { id, toReplies -> navController.navigate(WearRoutes.feed(id, toReplies)) },
                            onOpenUser = { uid -> navController.navigate(WearRoutes.user(uid)) },
                            onOpenTopic = { tag, id -> navController.navigate(WearRoutes.topic(tag, id)) },
                            onOpenApp = { id -> navController.navigate(WearRoutes.app(id)) },
                            onOpenImage = { urls, index ->
                                val key = WearNavCache.putGallery(urls)
                                navController.navigate(WearRoutes.gallery(key, index))
                            },
                            onOpenSearch = { navController.navigate(WearRoutes.SEARCH) },
                            onOpenMine = { navController.navigate(WearRoutes.MINE) },
                            onOpenCompose = { navController.navigate(WearRoutes.composer("new", hint = "分享你的想法…")) },
                        )
                    }

                    composable(
                        route = "feed/{id}?replies={replies}",
                        arguments = listOf(
                            navArgument("id") { type = NavType.StringType },
                            navArgument("replies") { type = NavType.IntType; defaultValue = 0 },
                        ),
                    ) { entry ->
                        val id = Uri.decode(entry.arguments?.getString("id").orEmpty())
                        val toReplies = (entry.arguments?.getInt("replies") ?: 0) == 1
                        WearFeedDetailScreen(
                            container = container,
                            feedId = id,
                            scrollToReplies = toReplies,
                            onOpenUser = { uid -> navController.navigate(WearRoutes.user(uid)) },
                            onOpenTopic = { tag, tid -> navController.navigate(WearRoutes.topic(tag, tid)) },
                            onOpenImage = { urls, index ->
                                val key = WearNavCache.putGallery(urls)
                                navController.navigate(WearRoutes.gallery(key, index))
                            },
                            onOpenSubReply = { reply ->
                                val key = WearNavCache.putReply(reply)
                                navController.navigate(WearRoutes.subReply(reply.id.orEmpty(), key))
                            },
                            onOpenComposer = { type, tid, hint ->
                                navController.navigate(WearRoutes.composer(type, tid, hint))
                            },
                            onOpenCollections = { fid ->
                                navController.navigate("${WearRoutes.COLLECTIONS}?feedId=${Uri.encode(fid)}")
                            },
                        )
                    }

                    composable(
                        route = "subreply/{originId}/{cacheKey}",
                        arguments = listOf(
                            navArgument("originId") { type = NavType.StringType },
                            navArgument("cacheKey") { type = NavType.StringType },
                        ),
                    ) { entry ->
                        val key = Uri.decode(entry.arguments?.getString("cacheKey").orEmpty())
                        val origin = WearNavCache.getReply(key)
                        if (origin != null) {
                            WearSubReplyScreen(
                                container = container,
                                origin = origin,
                                onOpenUser = { uid -> navController.navigate(WearRoutes.user(uid)) },
                                onOpenImage = { urls, index ->
                                    val gKey = WearNavCache.putGallery(urls)
                                    navController.navigate(WearRoutes.gallery(gKey, index))
                                },
                                onOpenComposer = { type, tid, hint ->
                                    navController.navigate(WearRoutes.composer(type, tid, hint))
                                },
                            )
                        } else {
                            WearListScaffold { item { WearEmptyCard("回复内容已过期，请返回重开") } }
                        }
                    }

                    composable(
                        route = "user/{uid}",
                        arguments = listOf(navArgument("uid") { type = NavType.StringType }),
                    ) { entry ->
                        val uid = Uri.decode(entry.arguments?.getString("uid").orEmpty())
                        WearUserScreen(
                            container = container,
                            uid = uid,
                            onOpenFeed = { id, r -> navController.navigate(WearRoutes.feed(id, r)) },
                            onOpenImage = { urls, index ->
                                val gKey = WearNavCache.putGallery(urls)
                                navController.navigate(WearRoutes.gallery(gKey, index))
                            },
                        )
                    }

                    composable(
                        route = "topic?tag={tag}&id={id}",
                        arguments = listOf(
                            navArgument("tag") { type = NavType.StringType; defaultValue = "" },
                            navArgument("id") { type = NavType.StringType; defaultValue = "" },
                        ),
                    ) { entry ->
                        val tag = Uri.decode(entry.arguments?.getString("tag").orEmpty())
                        val id = Uri.decode(entry.arguments?.getString("id").orEmpty())
                        WearTopicScreen(
                            container = container,
                            tag = tag.ifBlank { null },
                            id = id.ifBlank { null },
                            onOpenFeed = { fid, r -> navController.navigate(WearRoutes.feed(fid, r)) },
                            onOpenUser = { uid -> navController.navigate(WearRoutes.user(uid)) },
                            onOpenImage = { urls, index ->
                                val gKey = WearNavCache.putGallery(urls)
                                navController.navigate(WearRoutes.gallery(gKey, index))
                            },
                        )
                    }

                    composable(
                        route = "app/{id}",
                        arguments = listOf(navArgument("id") { type = NavType.StringType }),
                    ) { entry ->
                        WearAppDetailScreen(container, Uri.decode(entry.arguments?.getString("id").orEmpty()))
                    }

                    composable(WearRoutes.SEARCH) {
                        WearSearchScreen(container) { keyword ->
                            navController.navigate(WearRoutes.searchResult(keyword))
                        }
                    }

                    composable(
                        route = "search_result/{keyword}",
                        arguments = listOf(navArgument("keyword") { type = NavType.StringType }),
                    ) { entry ->
                        val kw = Uri.decode(entry.arguments?.getString("keyword").orEmpty())
                        WearSearchResultScreen(
                            container = container,
                            keyword = kw,
                            onOpenFeed = { id, r -> navController.navigate(WearRoutes.feed(id, r)) },
                            onOpenUser = { uid -> navController.navigate(WearRoutes.user(uid)) },
                            onOpenTopic = { tag, tid -> navController.navigate(WearRoutes.topic(tag, tid)) },
                            onOpenApp = { aid -> navController.navigate(WearRoutes.app(aid)) },
                            onOpenImage = { urls, index ->
                                val gKey = WearNavCache.putGallery(urls)
                                navController.navigate(WearRoutes.gallery(gKey, index))
                            },
                        )
                    }

                    composable(
                        route = "gallery/{cacheKey}/{index}",
                        arguments = listOf(
                            navArgument("cacheKey") { type = NavType.StringType },
                            navArgument("index") { type = NavType.IntType },
                        ),
                    ) { entry ->
                        val key = Uri.decode(entry.arguments?.getString("cacheKey").orEmpty())
                        val idx = entry.arguments?.getInt("index") ?: 0
                        WearImageViewerScreen(
                            container = container,
                            urls = WearNavCache.getGallery(key),
                            initialIndex = idx,
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable(WearRoutes.MINE) {
                        WearMineScreen(
                            container = container,
                            onOpenLogin = { navController.navigate(WearRoutes.LOGIN) },
                            onOpenAccounts = { navController.navigate(WearRoutes.ACCOUNTS) },
                            onOpenUser = { uid -> navController.navigate(WearRoutes.user(uid)) },
                            onOpenNotifications = { type -> navController.navigate(WearRoutes.notifications(type)) },
                            onOpenLocalList = { kind -> navController.navigate(WearRoutes.localList(kind)) },
                            onOpenCollections = { navController.navigate(WearRoutes.COLLECTIONS) },
                            onOpenSettings = { navController.navigate(WearRoutes.SETTINGS) },
                        )
                    }

                    composable(
                        route = "notifications/{type}",
                        arguments = listOf(navArgument("type") { type = NavType.StringType }),
                    ) { entry ->
                        WearNotificationsScreen(
                            container = container,
                            type = Uri.decode(entry.arguments?.getString("type").orEmpty()),
                            onOpenFeed = { id, r -> navController.navigate(WearRoutes.feed(id, r)) },
                            onOpenUser = { uid -> navController.navigate(WearRoutes.user(uid)) },
                            onOpenChat = { ukey, uid, name -> navController.navigate(WearRoutes.chat(ukey, uid, name)) },
                        )
                    }

                    composable(
                        route = "chat/{ukey}/{uid}/{username}",
                        arguments = listOf(
                            navArgument("ukey") { type = NavType.StringType },
                            navArgument("uid") { type = NavType.StringType },
                            navArgument("username") { type = NavType.StringType },
                        ),
                    ) { entry ->
                        WearChatScreen(
                            container = container,
                            ukey = Uri.decode(entry.arguments?.getString("ukey").orEmpty()),
                            uid = Uri.decode(entry.arguments?.getString("uid").orEmpty()),
                            username = Uri.decode(entry.arguments?.getString("username").orEmpty()),
                            onOpenImage = { urls, index ->
                                val gKey = WearNavCache.putGallery(urls)
                                navController.navigate(WearRoutes.gallery(gKey, index))
                            },
                        )
                    }

                    composable(
                        route = "composer/{targetType}?id={id}&hint={hint}",
                        arguments = listOf(
                            navArgument("targetType") { type = NavType.StringType },
                            navArgument("id") { type = NavType.StringType; defaultValue = "" },
                            navArgument("hint") { type = NavType.StringType; defaultValue = "" },
                        ),
                    ) { entry ->
                        WearComposerScreen(
                            container = container,
                            targetType = Uri.decode(entry.arguments?.getString("targetType").orEmpty()),
                            targetId = Uri.decode(entry.arguments?.getString("id").orEmpty()),
                            hint = Uri.decode(entry.arguments?.getString("hint").orEmpty()),
                            onDone = { navController.popBackStack() },
                        )
                    }

                    composable(
                        route = "${WearRoutes.COLLECTIONS}?feedId={feedId}",
                        arguments = listOf(navArgument("feedId") { type = NavType.StringType; defaultValue = "" }),
                    ) { entry ->
                        val fid = Uri.decode(entry.arguments?.getString("feedId").orEmpty()).ifBlank { null }
                        WearCollectionsScreen(container, fid)
                    }

                    composable(
                        route = "local/{kind}",
                        arguments = listOf(navArgument("kind") { type = NavType.StringType }),
                    ) { entry ->
                        WearLocalListScreen(
                            container = container,
                            kind = Uri.decode(entry.arguments?.getString("kind").orEmpty()),
                            onOpenFeed = { id -> navController.navigate(WearRoutes.feed(id)) },
                            onOpenUser = { uid -> navController.navigate(WearRoutes.user(uid)) },
                            onOpenTopic = { tag, tid -> navController.navigate(WearRoutes.topic(tag, tid)) },
                        )
                    }

                    composable(WearRoutes.ACCOUNTS) {
                        WearAccountsScreen(container) { navController.navigate(WearRoutes.LOGIN) }
                    }

                    composable(WearRoutes.LOGIN) {
                        WearLoginScreen(container) { navController.popBackStack() }
                    }

                    composable(WearRoutes.SETTINGS) {
                        WearSettingsScreen(container) { navController.navigate(WearRoutes.deviceIdentity()) }
                    }

                    composable(WearRoutes.deviceIdentity()) {
                        WearDeviceIdentityScreen(container)
                    }
                }
            }

            // Full-screen GeckoView CAPTCHA overlay lives ABOVE SwipeDismissableNavHost so
            // horizontal puzzle drags can never accidentally trigger Wear OS swipe-to-dismiss.
            pendingCaptcha?.let { active ->
                WearCaptchaOverlay(
                    pending = active,
                    container = container,
                    initialMode = settings.captchaMode,
                )
            }
        }
    }
}
