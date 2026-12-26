package best.spaghetcodes.kira.gui.render

/** Les icônes du mod. Les numéros sont ceux de `tools/fonts/build_fonts.py`. */
enum class Icon(code: Int) {
    HOME(0xE000),
    CROSSHAIR(0xE001),
    REPEAT(0xE002),
    MONITOR(0xE003),
    CHART(0xE004),
    BRAIN(0xE005),
    PULSE(0xE006),
    SEARCH(0xE007),
    CLOSE(0xE008),
    CHECK(0xE009),
    CARET_DOWN(0xE00A),
    CARET_RIGHT(0xE00B),
    RESET(0xE00C),
    ARROW_RIGHT(0xE00D),
    PLAY(0xE010),
    STOP(0xE011),
    COPY(0xE012),
    FOLDER(0xE013),
    TRASH(0xE014),
    WARNING(0xE015),
    CHECK_CIRCLE(0xE016),
    INFO(0xE018),
    CLOCK(0xE01A),
    TROPHY(0xE01B),
    MOVE(0xE01E),
    SKULL(0xE021),
    CHAT(0xE022),
    POWER(0xE023),
    HOURGLASS(0xE024),
    CAMERA(0xE025),
    CLICK(0xE026),
    SHIELD(0xE027),
    SLIDERS(0xE028),

    // Un symbole par mode
    SWORD(0xE030),
    STRATEGY(0xE031),
    LIGHTNING(0xE032),
    FLAME(0xE033),
    FIST(0xE034),
    BOXING_GLOVE(0xE035),
    TARGET(0xE036),
    FLASK(0xE037);

    val char: Char = code.toChar()
}
