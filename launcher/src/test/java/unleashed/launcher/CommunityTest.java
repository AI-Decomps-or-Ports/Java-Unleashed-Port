package unleashed.launcher;

import static org.junit.Assert.*;

import org.junit.Test;

/** The DISCORD button (Links.DISCORD): on the main menu and REPORT BUG, and it asks before leaving. */
public class CommunityTest {
    private static int discordWidget(Launcher l, LauncherTest.FakePlatform p) {
        return l.communityWidget;
    }

    @Test
    public void theMainMenuHasItAndItAsksBeforeOpeningTheBrowser() {
        for (boolean desktop : new boolean[] {false}) { // the PC's main menu is its own (PcScreens), tested there
            LauncherTest.FakePlatform p = EditorDrawerTest.platform(desktop, true);
            Launcher l = EditorDrawerTest.home(p);
            int d = discordWidget(l, p);
            assertTrue("a DISCORD button on the main menu", d >= 0);
            EditorDrawerTest.tapWidget(l, p, d);
            assertEquals(Launcher.M_CONFIRM, l.modal);
            assertEquals("nothing opens before the answer", 0, p.calls.stream().filter(c -> c.startsWith("open")).count());
            assertEquals("the selection starts on NO", 0, l.ui.focus);
            l.ui.nav(Ui.NAV_BACK); // B / Esc / BACK: no
            EditorDrawerTest.frame(l, p, 960, 540);
            EditorDrawerTest.frame(l, p, 960, 540);
            assertEquals(Launcher.M_NONE, l.modal);
            assertFalse(p.calls.contains("open " + Links.DISCORD));
            EditorDrawerTest.tapWidget(l, p, d);
            EditorDrawerTest.frame(l, p, 960, 540); // the question's buttons are where a tap goes now
            EditorDrawerTest.tapWidget(l, p, 1); // YES
            assertTrue(p.calls.contains("open " + Links.DISCORD));
            assertEquals(Launcher.M_NONE, l.modal);
        }
    }

    @Test
    public void withNoBrowserTheAddressIsShown() {
        LauncherTest.FakePlatform p = EditorDrawerTest.platform(false, true);
        p.noBrowser = true;
        Launcher l = EditorDrawerTest.home(p);
        l.askDiscord();
        EditorDrawerTest.frame(l, p, 960, 540);
        EditorDrawerTest.tapWidget(l, p, 1); // YES
        assertEquals(Launcher.M_ERROR, l.modal);
        assertTrue(l.modalText.contains(Links.DISCORD_SHOWN));
        assertTrue("and copied (the lettering has capitals only)", p.calls.contains("copy"));
    }

    @Test
    public void reportBugOffersItTooAndKeepsPrevFirst() {
        LauncherTest.FakePlatform p = EditorDrawerTest.platform(false, true);
        Launcher l = EditorDrawerTest.home(p);
        l.bugReport.enter(Launcher.S_HOME);
        EditorDrawerTest.frame(l, p, 960, 540);
        int d = discordWidget(l, p);
        assertTrue("a DISCORD button on REPORT BUG", d > 0);
        assertEquals(Launcher.S_BUG_REPORT, l.screen());
    }

    @Test
    public void theIconIsTheWebsitesTypingBubble() {
        assertEquals("13 x 11 launcher pixels", 11, Launcher.COMMUNITY_ICON.length);
        for (String row : Launcher.COMMUNITY_ICON) assertEquals(13, row.length());
        assertEquals("three two-pixel dots in a row", "OFFWWFWWFWWFO", Launcher.COMMUNITY_ICON[4]);
        assertEquals("OFFWWFWWFWWFO", Launcher.COMMUNITY_ICON[5]);
        int white = 0;
        for (String row : Launcher.COMMUNITY_ICON) for (char c : row.toCharArray()) if (c == 'W') white++;
        assertEquals("no other white (no eyes)", 12, white);
    }

    @Test
    public void theInviteIsTheProjectsServer() {
        assertEquals("https://discord.gg/H9gEXphVtw", Links.DISCORD);
        assertTrue(Links.DISCORD.endsWith(Links.DISCORD_SHOWN));
    }
}
