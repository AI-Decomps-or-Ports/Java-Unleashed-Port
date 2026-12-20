package unleashed.android.launcher;

/** The launcher notice, shared by the first-run screen and the credits reminder. */
final class AiDisclosure {
    private AiDisclosure() {}

    // A versioned key lets a substantially changed notice be shown again deliberately in the future.
    static final String ACKNOWLEDGED = "ai_disclosure_acknowledged_v1";
    static final String TITLE = "A NOTE ABOUT AI";
    static final String DEVELOPMENT = "The decompilation and this Android port were made with the help of AI: "
            + "Claude (Anthropic) and ChatGPT (OpenAI).";
    static final String SHOWCASE = "If you stream, make a YouTube video or otherwise showcase this port, "
            + "please mention that it was made with AI assistance. Thank you!";
    static final String YOUR_COPY = "This is an unofficial fan project, not affiliated with Gameloft or SEGA. "
            + "You need your own copy of the original Java game.";
    static final String CREDITS_NOTE = "AI-assisted decompilation and port: Claude (Anthropic) wrote most "
            + "of the code; ChatGPT (OpenAI) helped with tools, reviews and docs. See AI INFO.";
}
