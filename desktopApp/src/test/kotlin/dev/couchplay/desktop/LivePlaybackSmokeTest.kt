package dev.couchplay.desktop

import dev.couchplay.desktop.player.LiveMpvPlayer
import dev.couchplay.shared.model.*
import java.awt.Rectangle
import java.awt.event.MouseEvent
import java.awt.image.BufferedImage
import java.util.UUID
import javax.swing.SwingUtilities
import kotlin.test.Test

// Opt-in integration check. Requires a public channel currently live under
// the same name on Kick and Twitch and a packaged helper on a private port.
class LivePlaybackSmokeTest {
    @Test fun linkedProviders() {
        val channel = System.getenv("ANDROMEDA_TEST_LIVE") ?: return
        require(System.getenv("LIVE_CREATORS_DESKTOP_PORT") != null)
        val id = UUID.randomUUID().toString()
        val sources = listOf("kick","twitch").associateWith { LiveSource(it,channel) }
        val creator = LiveChannel(id,channel,sources,"kick",false,false)
        val prefs = UserPreferences(liveLibrary=LiveLibrary(System.currentTimeMillis(),listOf(creator),
            emptyList(),emptyList(),mapOf(id to LiveDefaults("kick","twitch")),emptyMap(),false,true,true))
        val pane = checkNotNull(LiveCreatorsPane.bundled(UserProfile(id,"LIVE Test")))
        fun field(key: String) = pane.javaClass.getDeclaredField(key).apply { isAccessible=true }.get(pane)
        fun click(x: Int,y: Int) {
            SwingUtilities.invokeAndWait {
                for (event in listOf(MouseEvent.MOUSE_MOVED,MouseEvent.MOUSE_PRESSED,MouseEvent.MOUSE_RELEASED)) {
                    pane.dispatchEvent(MouseEvent(pane,event,System.currentTimeMillis(),0,x,y,1,false))
                }
            }
        }
        fun awaitVideo(platform: String) {
            var prior: BufferedImage? = null
            var frames = 0
            repeat(150) {
                Thread.sleep(200)
                synchronized(field("frames")!!) {
                    val image = field("video") as? BufferedImage
                    if (field("nativePlayer") is LiveMpvPlayer && image != null &&
                        field("streamDetail").toString().contains(platform,true) && image !== prior &&
                        (1..8).any { image.getRGB(image.width*it/9,image.height/2) and 0xffffff != 0 }) {
                        prior=image
                        frames++
                    }
                }
                if (frames>=5) {
                    println("verified native $platform frames")
                    return
                }
            }
            error("No native $platform frames, detail=${field("streamDetail")}, bar=${field("bar")}")
        }
        try {
            SwingUtilities.invokeAndWait {
                pane.setSize(1200,720)
                pane.showPage(false,prefs) {}
            }
            Thread.sleep(5500)
            click(150,210)
            awaitVideo("kick")
            SwingUtilities.invokeAndWait {
                pane.dispatchEvent(MouseEvent(pane,MouseEvent.MOUSE_MOVED,System.currentTimeMillis(),0,750,500,0,false))
            }
            Thread.sleep(600)
            val bar = field("bar") as Rectangle
            click(bar.x+bar.width-168,bar.y+bar.height/2)
            Thread.sleep(700)
            click(570,340)
            awaitVideo("twitch")
        } finally {
            SwingUtilities.invokeAndWait { pane.leave(); pane.close() }
        }
    }
}
