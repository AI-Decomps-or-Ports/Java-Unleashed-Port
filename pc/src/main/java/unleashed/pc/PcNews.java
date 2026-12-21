package unleashed.pc;

/**
 * What the main menu's NEWS panel shows: the latest release's tag and notes (plain text) with the day
 * they were read, or a message (off, checking, nothing yet). Kept in the settings folder
 * ({@code news.properties}) so it shows when the computer is offline; it is read only by the update
 * check at start, so turning AUTO CHECK AT START off also stops the news.
 */
final class PcNews {
    final String tag, notes, checked, message;

    PcNews(String tag, String notes, String checked, String message) {
        this.tag = tag;
        this.notes = notes;
        this.checked = checked;
        this.message = message;
    }

    static PcNews message(String m) {
        return new PcNews(null, null, null, m);
    }
}
