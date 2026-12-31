package com.drhadrian.ratings

import android.graphics.Bitmap
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.drhadrian.ratings.ui.RatingsTheme
import com.drhadrian.ratings.ui.Root
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private class MemoryStore(private val start: Library) : Store {
    override fun load() = start
    override fun save(library: Library) = Unit
}

/** Knows the invented titles that aren't in the library yet. */
private class Pretend(private val titles: List<Title>) : Source {
    override val prefix = ""
    override suspend fun search(text: String) = titles.filter { plain(text) in plain(it.name) }
    override suspend fun details(title: Title) = title
}

/** The real screens on a real Android, with the invented titles of the design, so the pictures can be laid beside it. */
@RunWith(AndroidJUnit4::class)
class ScreenTest {
    @get:Rule
    val screen = createAndroidComposeRule<ComponentActivity>()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val today = LocalDate.of(2026, 12, 27)

    private fun day(text: String) = LocalDate.parse(text).toEpochDay()

    /** Covers lie in the test package; the app reads them from a file. */
    private fun cover(name: String): String {
        val file = File(instrumentation.targetContext.cacheDir, "$name.jpg")
        if (!file.exists()) instrumentation.context.assets.open("covers/$name.jpg").use { from -> file.outputStream().use { from.copyTo(it) } }
        return "file://${file.path}"
    }

    private fun title(id: String, kind: Kind, name: String, by: String = "", year: Int? = null, minutes: Int = 0, parts: List<Part> = emptyList(), released: String? = null, label: String = "", about: String = "") =
        Title(id, kind, name, by, year, released?.let(::day), minutes, label, about, cover(id), parts, checked = 99_999, asked = DETAILS, genres = listOfNotNull(genres[id]), episode = mapOf("street" to 52, "grass" to 28)[id] ?: 0, over = id == "street")

    private val genres by lazy {
        mapOf(
            "june" to "Pop", "north" to "Drama", "tide" to "Folk", "suns" to "Indie", "light" to "Mystery", "glass" to "Electronic", "platform" to "Drama", "ferry" to "Drama", "field" to "Folk", "halo" to "Electronic", "room" to "Horror",
            "umbrella" to "Drama", "satellite" to "Electronic", "map" to "Drama", "street" to "Mystery", "orchard" to "Folk", "storm" to "Indie", "boats" to "Comedy", "grass" to "Comedy",
        )
    }

    private fun parts(id: String, season: Int, vararg names: String) = names.mapIndexed { i, name -> Part("$id$season${i + 1}", name, i + 1, season) }
    private fun many(id: String, count: Int) = List(count) { Part("$id$it", "Part ${it + 1}", it + 1, 1) }

    private val shift = parts("light", 1, "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight") + listOf("light" to "Lamp Oil", "north" to "Two Keepers", "ferry" to "Fog Signal", "salt" to "Northerly", "platform" to "Dawn Log").mapIndexed { i, (art, name) -> Part("light2${i + 1}", name, i + 1, 2, cover(art)) } + listOf(6, 7, 8).map { Part("light2$it", "Night $it", it, 2) }

    private val titles = listOf(
        title("tide", Kind.Music, "Low Tide Radio", "Mara Veld", 2025, 37, parts("tide", 1, "Harbour Lights Off", "Low Tide Radio", "Mostly Weather", "Your Coat, My Chair", "Eastbound", "Salt in the Amp", "Small Hours FM", "Signal Lost"), "2025-04-04", "Pier Nine", "Eight songs recorded in a harbour office over one winter, mostly at night, with the window open."),
        title("north", Kind.Film, "North of Quiet", "Sana Holm", 2025, 117, released = "2025-02-20", about = "Two sisters keep a weather station running through a winter without sun, and stop telling each other what they hear outside."),
        title("light", Kind.Series, "Lighthouse Shift", "Kanal Nord", 2024, parts = shift, released = "2024-10-09", about = "Three keepers share a lighthouse that nobody has ordered them to leave. Every episode is one shift.").copy(seasons = listOf(Season(1, cover("ferry"), day("2023-10-11"), "The first winter, before the lamp was theirs."), Season(2, null, day("2024-10-09")))),
        title("ferry", Kind.Series, "Ferrymen", year = 2025, parts = parts("ferry", 1, "First Boat", "Slack Water", "Spring Tide", "Low Water", "Drift", "Landing")),
        title("salt", Kind.Music, "Salt Year", "Ada Morrow"), title("suns", Kind.Music, "Paper Suns", "The Okay Hours"), title("june", Kind.Music, "June, Repeating", "Ada Morrow"), title("glass", Kind.Music, "Glasshouse", "Nora Finch"),
        title("platform", Kind.Film, "The Long Platform", year = 2023), title("field", Kind.Music, "Field Notes", "Ilse Brandt", 1994), title("halo", Kind.Music, "Halogen", "Tor Linde", 2012), title("room", Kind.Series, "Room Eleven", year = 2022),
        title("kitchen", Kind.Music, "Small Kitchen", "Pia Lorne"), title("bus", Kind.Film, "Night Bus", year = 2024),
        title("umbrella", Kind.Film, "Red Umbrella", year = 2026, minutes = 112), title("satellite", Kind.Music, "Slow Satellites", minutes = 46, parts = many("satellite", 11)), title("map", Kind.Film, "The Cartographer", minutes = 131, released = "2027-01-15"),
        title("street", Kind.Series, "Marrow Street", parts = many("street", 8)), title("orchard", Kind.Music, "Orchard, Late", minutes = 38, parts = many("orchard", 9)), title("storm", Kind.Music, "Heat Lightning", parts = many("storm", 12), released = "2027-02-05"),
        title("boats", Kind.Film, "Paper Boats", minutes = 94), title("grass", Kind.Series, "Tall Grass", parts = many("grass", 6)),
    )

    private val new = listOf(
        title("window", Kind.Film, "North Window", "Jonas Weil", 2026, 108, released = "2026-11-12", about = "A retired cartographer moves into a flat with one window and starts drawing the street he can see from it."),
        title("noon", Kind.Music, "Noon Shadow", "Ilse Brandt"), title("garden", Kind.Series, "Nobody's Garden", year = 2026), title("tram", Kind.Music, "Nocturne for Trams", "Tor Linde"),
    )

    private fun library(): Library {
        var id = 0L
        fun entry(day: String, title: String, score: Int?, note: String = "", part: String? = null) = Entry(++id, title, part, day(day), score, note)
        val entries = listOf(
            entry("2026-03-03", "north", 88), entry("2026-05-06", "tide", 79), entry("2026-11-10", "light", null, part = "light28"), entry("2026-11-28", "tide", 87, "Sounds like the last ferry home."),
            entry("2026-12-02", "room", 31, "Gave up halfway."), entry("2026-12-05", "june", 94, "Third time this month."), entry("2026-12-08", "field", 72), entry("2026-12-12", "glass", 75), entry("2026-12-12", "bus", 80), entry("2026-12-12", "platform", 76),
            entry("2026-12-10", "ferry", 73, part = "ferry11"), entry("2026-12-13", "ferry", null, part = "ferry12"), entry("2026-12-16", "glass", 79), entry("2026-12-19", "light", 81, "Gets good once the lamp goes out.", seasonId(2)), entry("2026-01-19", "light", 74, part = seasonId(1)),
            entry("2026-12-20", "tide", 84, part = "tide11"), entry("2026-12-20", "tide", 96, part = "tide12"), entry("2026-12-20", "tide", 71, part = "tide13"), entry("2026-12-20", "tide", null, part = "tide15"),
            entry("2026-12-22", "halo", 61), entry("2026-12-24", "kitchen", 70), entry("2026-12-24", "north", 92, "Watched with the lights off. Nobody said a word until the credits were over."),
            entry("2026-12-26", "suns", 84, "Side two is where it gets good. The first half takes its time, but it earns it."), entry("2026-12-27", "salt", null),
            entry("2026-12-27", "light", 93, part = "light21"), entry("2026-12-27", "light", 91, part = "light22"),
        ).filter { it.part != "light28" }
        val later = listOf(
            Wish("umbrella", day("2026-12-26"), "Mia recommended it."), Wish("satellite", day("2026-12-25")), Wish("map", day("2026-12-24"), "Same director as North of Quiet."),
            Wish("street", day("2026-12-15"), "For a rainy weekend. Everyone says the third episode changes everything."), Wish("orchard", day("2026-12-10")), Wish("storm", day("2026-12-04"), "Loved the first one."),
            Wish("boats", day("2026-11-20")), Wish("grass", day("2026-11-04"), "Short episodes, good for the train."),
        )
        return Library(titles, entries, later)
    }

    private fun show(library: Library = library(), dark: Boolean = false, text: Float = 1f): AppModel {
        val model = AppModel(MemoryStore(library), Catalogue(listOf(listOf(Pretend(new)))), { today }, typing = 0)
        screen.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, text)) { RatingsTheme(dark) { Root(model) } }
        }
        screen.waitForIdle()
        return model
    }

    /** Lays a picture beside the test results, once the covers are there. */
    private fun shot(name: String) {
        screen.waitForIdle()
        Thread.sleep(500)
        screen.waitForIdle()
        val folder = File(instrumentation.targetContext.getExternalFilesDir(null), "shots").apply { mkdirs() }
        val picture = screen.onAllNodes(isRoot()).onFirst().captureToImage().asAndroidBitmap()
        File(folder, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun place(label: String) = screen.onAllNodesWithContentDescription(label).onFirst().fetchSemanticsNode().positionInRoot

    private fun tap(label: String) = screen.onAllNodesWithContentDescription(label).onFirst().performClick()

    private fun pages(mode: String, dark: Boolean) {
        val model = show(dark = dark)
        shot("home-$mode")
        val open = { id: String -> screen.runOnIdle { model.choose(Tab.Library); model.open((titles + new).first { it.id == id }) } }
        for ((id, name) in listOf("tide" to "album", "north" to "film", "window" to "film-new", "light" to "series")) {
            open(id)
            shot("$name-$mode")
        }
        open("tide")
        screen.onNodeWithText("Change").performClick()
        shot("rating-card-$mode")
        screen.runOnIdle { model.set(24) }
        shot("rating-card-low-$mode")
        screen.runOnIdle { model.set(91); model.save() }
        shot("album-saved-$mode")
        screen.runOnIdle { model.forget(); model.choose(Tab.Library) }
        shot("library-$mode")
        screen.onNodeWithText("Later").performClick()
        shot("later-$mode")
        tap("Search")
        shot("search-$mode")
        screen.runOnIdle { model.add(); model.search("no") }
        shot("search-new-$mode")
        tap("Diary")
        shot("diary-$mode")
        tap("Show as a calendar")
        shot("diary-month-$mode")
    }

    @Test
    fun picturesLight() = pages("light", false)

    @Test
    fun picturesDark() = pages("dark", true)

    @Test
    fun largeText() {
        val model = show(text = 1.6f)
        shot("large-home")
        screen.runOnIdle { model.open(new[0]) }
        shot("large-film-new")
        screen.runOnIdle { model.open(titles[2]) }
        shot("large-series")
        screen.runOnIdle { model.rateAll(titles[2], 1) }
        shot("large-all")
        screen.runOnIdle { model.back() }
        screen.runOnIdle { model.rate(titles[0]) }
        shot("large-rating-card")
        screen.runOnIdle { model.cancel(); model.choose(Tab.Library) }
        shot("large-library")
    }

    @Test
    fun beginning() {
        show(Library())
        shot("empty-home")
        tap("Library")
        shot("empty-library")
        tap("Diary")
        screen.onNodeWithText("Rate something and it shows up here.").assertExists()
        tap("Search")
        screen.onNodeWithText("What did you finish last?").assertExists()
    }

    @Test
    fun rateWithButtonsAndTakeItBack() {
        val model = show()
        screen.runOnIdle { model.open(titles[0]) }
        screen.onNodeWithText("Change").performClick()
        tap("One tenth higher")
        assertEquals(88, model.rating!!.value)
        screen.onNodeWithContentDescription("Type your score").performClick()
        screen.onNodeWithContentDescription("Type your score").performTextReplacement("6,4")
        assertEquals(64, model.rating!!.value)
        screen.onNodeWithContentDescription("Type your score").performImeAction()
        Thread.sleep(800)
        screen.onNodeWithContentDescription("28 Nov. Change the day").performClick()
        screen.onNodeWithText("Yesterday").performClick()
        shot("rating-card-yesterday")
        screen.onNodeWithContentDescription("Change the note, Sounds like the last ferry home.").performClick()
        screen.onNodeWithContentDescription("A line about it").performTextReplacement("Better at night")
        shot("rating-card-note")
        screen.onNodeWithContentDescription("A line about it").performImeAction()
        // The card comes down together with the phone's keyboard, which takes real time.
        Thread.sleep(800)
        shot("rating-card-filled")
        screen.onNodeWithText("Save change").performClick()
        screen.waitForIdle()
        assertNull(model.rating)
        assertEquals("changed, not added", 2, model.overview.history("tide").size)
        assertEquals(listOf<Any?>(64, "Better at night", today.minusDays(1).toEpochDay()), model.overview.history("tide").first().let { listOf(it.score, it.note, it.day) })
        screen.onNodeWithText("Undo").performClick()
        assertEquals(87, model.overview.score("tide"))
        tap("More")
        shot("album-menu")
        screen.onNodeWithText("Rate again").performClick()
        shot("rating-card-again")
        screen.onNodeWithText("Save new rating").performClick()
        assertEquals(3, model.overview.history("tide").size)
    }

    @Test
    fun seasonsAreOneByOne() {
        val model = show()
        screen.runOnIdle { model.open(titles[2]) }
        screen.waitForIdle()
        screen.onNodeWithText("Season 2").performClick()
        screen.waitForIdle()
        Thread.sleep(400)
        // A menu is a window of its own, so this takes the whole screen.
        File(File(instrumentation.targetContext.getExternalFilesDir(null), "shots"), "season-menu.png").outputStream().use { instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
        screen.onNodeWithText("Season 1").performClick()
        shot("season-one")
        screen.onNodeWithContentDescription("Your score, 7.4. Change it").performClick()
        screen.onNodeWithContentDescription("Your score for Lighthouse Shift, season 1").assertExists()
        tap("One tenth higher")
        screen.onNodeWithText("Save change").performClick()
        screen.waitForIdle()
        assertEquals(listOf(75, 81, 78), listOf(model.overview.score("light", seasonId(1)), model.overview.score("light", seasonId(2)), model.overview.score("light")))
    }

    @Test
    fun theSelectionFollowsTheFinger() {
        val model = show()
        val home = screen.onNodeWithContentDescription("Home")
        home.performTouchInput { down(center); moveBy(Offset(30 * density, 0f)); repeat(9) { moveBy(Offset(20 * density, 0f), 30) } }
        shot("follow-bar")
        assertEquals("the page comes along", Tab.Diary, model.tab)
        home.performTouchInput { up() }
        screen.waitForIdle()
        assertEquals(Tab.Diary, model.tab)
        halfway("follow-tap", 90) { tap("Home") }
        tap("Library")
        val all = screen.onNodeWithContentDescription("All")
        all.performTouchInput { down(center); moveBy(Offset(16 * density, 0f)); moveBy(Offset(36 * density, 0f), 60) }
        shot("follow-filter-between")
        all.performTouchInput { moveBy(Offset(54 * density, 0f), 60); up() }
        shot("follow-filter")
        screen.onNodeWithText("Low Tide Radio").assertExists()
        assertEquals(0, screen.onAllNodesWithText("North of Quiet").fetchSemanticsNodes().size)
    }

    /** Stops in the middle of a movement and takes a picture. */
    private fun halfway(name: String, after: Long, start: () -> Unit) {
        screen.mainClock.autoAdvance = false
        start()
        screen.mainClock.advanceTimeBy(after)
        Thread.sleep(300)
        val folder = File(instrumentation.targetContext.getExternalFilesDir(null), "shots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { screen.onAllNodes(isRoot()).onFirst().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
        screen.mainClock.autoAdvance = true
        screen.waitForIdle()
    }

    @Test
    fun goingThereAndBack() {
        val model = show()
        Thread.sleep(500)
        halfway("move-open", 170) { screen.onNodeWithText("Lighthouse Shift").performClick() }
        assertEquals(1, model.pages.size)
        halfway("move-close", 170) { tap("Back") }
        assertEquals(0, model.pages.size)
        halfway("move-tab", 200) { tap("Library") }
        screen.onNodeWithText("June, Repeating").performClick()
        screen.waitForIdle()
        val dispatcher = screen.activity.onBackPressedDispatcher
        fun pull(by: Float) = BackEventCompat(300f * by, 800f, by, BackEventCompat.EDGE_LEFT)
        screen.runOnUiThread { dispatcher.dispatchOnBackStarted(pull(0f)) }
        screen.waitForIdle()
        screen.runOnUiThread { dispatcher.dispatchOnBackProgressed(pull(0.7f)) }
        shot("move-back-gesture")
        screen.runOnUiThread { dispatcher.dispatchOnBackCancelled() }
        screen.waitForIdle()
        assertEquals("letting go early stays", 1, model.pages.size)
        screen.onNodeWithText("Change").assertExists()
        screen.runOnUiThread { dispatcher.dispatchOnBackStarted(pull(0f)); dispatcher.dispatchOnBackProgressed(pull(0.9f)) }
        screen.waitForIdle()
        screen.runOnUiThread { dispatcher.onBackPressed() }
        screen.waitForIdle()
        assertEquals(0, model.pages.size)
        screen.onNodeWithText("North of Quiet").assertExists()
        shot("move-after")
        screen.runOnUiThread { dispatcher.onBackPressed() }
        screen.waitForIdle()
        assertEquals("back ends at home", Tab.Home, model.tab)
    }

    @Test
    fun swipeTheCardDownToSave() {
        val model = show()
        screen.runOnIdle { model.open(titles[0]) }
        screen.onNodeWithText("Change").performClick()
        screen.onNodeWithContentDescription("Your score for Low Tide Radio").performSemanticsAction(SemanticsActions.SetProgress) { it(5.2f) }
        val line = screen.onNodeWithText("Between", substring = true)
        line.performTouchInput { swipe(center, center.copy(y = center.y + 60 * density), 600) }
        screen.waitForIdle()
        assertNotNull("a short way springs back", model.rating)
        line.performTouchInput { swipe(center, center.copy(y = center.y + 180 * density), 600) }
        screen.waitForIdle()
        assertNull(model.rating)
        assertEquals(52, model.overview.score("tide"))
    }

    @Test
    fun swipeSomethingOffTheListForLater() {
        val model = show()
        screen.runOnIdle { model.showsLater = true; model.choose(Tab.Library) }
        val row = screen.onNodeWithText("Red Umbrella")
        row.performTouchInput { swipe(center, center.copy(x = center.x - 80 * density), 400) }
        screen.waitForIdle()
        assertNotNull("a short way does nothing", model.overview.wish("umbrella"))
        row.performTouchInput { swipe(center, center.copy(x = center.x - 180 * density), 400) }
        screen.waitForIdle()
        assertNull(model.overview.wish("umbrella"))
        shot("later-seen")
        screen.onNodeWithText("Undo").performClick()
        assertNotNull(model.overview.wish("umbrella"))
    }

    @Test
    fun findSomethingNewAndKeepIt() {
        val model = show()
        tap("Add something")
        screen.onNode(hasSetTextAction()).performTextInput("north")
        screen.waitUntil(3_000) { screen.onAllNodesWithText("North Window").fetchSemanticsNodes().isNotEmpty() }
        tap("Keep North Window for later")
        assertNotNull(model.overview.wish("window"))
        screen.onNodeWithText("Added").assertExists()
        shot("search-added")
        screen.onNodeWithText("North Window").performClick()
        shot("film-later")
        // Switched on it is only an icon, but still says what it is.
        screen.onAllNodesWithText("Later").assertCountEquals(0)
        screen.onNodeWithContentDescription("Later").assertIsSelected()
        screen.onNodeWithContentDescription("Seen").performClick()
        shot("film-seen")
        assertNull(model.overview.wish("window"))
        tap("More")
        shot("menu")
        screen.onNodeWithText("Remove from library").performClick()
        assertNull(model.overview.title("window"))
        tap("Back")
        screen.onAllNodesWithText("In your library").assertCountEquals(1)
    }

    /** A window of its own lies over the page, so this takes the whole screen. */
    private fun window(name: String) {
        screen.waitForIdle()
        Thread.sleep(500)
        val folder = File(instrumentation.targetContext.getExternalFilesDir(null), "shots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun oneAfterTheOtherOnADayLongAgo() {
        val model = show()
        screen.runOnIdle { model.open(titles[2], season = 1) }
        screen.waitForIdle()
        shot("series-rate-all")
        screen.runOnIdle { model.rate(titles[2], shift[2]) }
        screen.waitForIdle()
        screen.onNodeWithContentDescription("Today. Change the day").performClick()
        screen.onNodeWithText("Other day").performClick()
        window("date-day")
        tap("Earlier month")
        screen.waitForIdle()
        tap("November 2026. Choose the year")
        window("date-years")
        screen.onNodeWithText("2024").performClick()
        screen.waitForIdle()
        screen.onNodeWithContentDescription("14 November 2024").performClick()
        assertEquals("a week is 48 high", 48f, (place("14 November 2024").y - place("7 November 2024").y) / screen.density.density, 0.5f)
        window("date-day-2024")
        tap("Year")
        window("date-year")
        tap("Month")
        screen.waitForIdle()
        screen.onNodeWithText("Feb").performClick()
        window("date-month")
        screen.onNodeWithText("Choose").performClick()
        screen.waitForIdle()
        screen.onNodeWithContentDescription("February 2024. Change the day").assertExists()
        shot("next-first")
        halfway("next-between", 90) { screen.onNodeWithText("Save and next").performClick() }
        screen.onNodeWithText("4 of 8, Four").assertExists()
        shot("next-second")
        tap("The one before")
        screen.waitForIdle()
        assertEquals("light13", model.rating!!.part!!.id)
        screen.onNodeWithText("Save").performClick()
        screen.waitForIdle()
        assertEquals(Exact.Month, model.overview.latest("light", "light13")!!.exact)
        screen.runOnIdle { model.rate(titles[2], shift[3]) }
        screen.waitForIdle()
        screen.onNodeWithContentDescription("February 2024. Change the day").assertExists()
    }

    @Test
    fun rateEverythingAtOnce() {
        val model = show(dark = true)
        screen.runOnIdle { model.open(titles[2], season = 1) }
        screen.waitForIdle()
        screen.onNodeWithText("Rate all").performClick()
        shot("all-empty")
        val before = place("Your score for Two").y
        screen.onNodeWithContentDescription("Your score for One").performSemanticsAction(SemanticsActions.SetProgress) { it(8.4f) }
        screen.waitForIdle()
        val two = screen.onNodeWithContentDescription("Your score for Two")
        assertEquals("the first score doesn't move the rows below", before, place("Your score for Two").y, 0.5f)
        two.performTouchInput { swipe(center, center.copy(x = center.x + 60 * density), 400) }
        val given = model.batch!!.scores.getValue("light12")
        assertEquals("the finger sets it", 66f, given.toFloat(), 4f)
        two.performTouchInput { swipe(center, center.copy(y = center.y - 200 * density), 400) }
        assertEquals("up and down only scrolls", given, model.batch!!.scores.getValue("light12"))
        shot("all-some")
        screen.onNodeWithText("Save 2 ratings").performClick()
        screen.waitForIdle()
        assertEquals(84, model.overview.score("light", "light11"))
        shot("all-saved")
        screen.onNodeWithText("Undo").performClick()
        assertNull(model.overview.score("light", "light11"))
    }

    /** The headings: nothing to see at the top, small while reading, and the second row comes back when scrolling up. */
    private fun headings(mode: String, dark: Boolean) {
        val model = show(dark = dark)
        fun move(by: Float) {
            screen.onAllNodes(isRoot()).onFirst().performTouchInput { swipe(center, center.copy(y = center.y + by * density), 500) }
            screen.waitForIdle()
        }
        move(-40f)
        shot("heading-home-rest-$mode")
        move(-160f)
        shot("heading-home-$mode")
        tap("Library")
        screen.onNodeWithText("Films").assertIsDisplayed()
        move(-200f)
        shot("heading-library-$mode")
        screen.onNodeWithText("Films").assertIsNotDisplayed()
        move(40f)
        shot("heading-library-up-$mode")
        screen.onNodeWithText("Films").assertIsDisplayed()
        screen.onNodeWithText("Films").performClick()
        shot("heading-library-films-$mode")
        tap("Search")
        move(-200f)
        shot("heading-search-$mode")
        tap("Diary")
        move(-300f)
        shot("heading-diary-$mode")
        tap("Show as a calendar")
        shot("heading-diary-month-$mode")
        screen.runOnIdle { model.rateAll(titles[2], 1) }
        move(-300f)
        shot("heading-all-$mode")
    }

    @Test
    fun headingsLight() = headings("light", false)

    @Test
    fun headingsDark() = headings("dark", true)

    /** Two seasons on one page: the title changes between them, and one button saves both. */
    private fun changeTheSeason(mode: String, dark: Boolean) {
        val model = show(dark = dark)
        screen.runOnIdle { model.open(titles[2], season = 1) }
        screen.waitForIdle()
        screen.onNodeWithText("Rate all").performClick()
        screen.onNodeWithContentDescription("Your score for One").performSemanticsAction(SemanticsActions.SetProgress) { it(8.4f) }
        shot("all-season-one$mode")
        screen.onNodeWithContentDescription("Season 1. Change the season").performClick()
        window("all-season-menu$mode")
        halfway("all-season-between$mode", 90) { screen.onNodeWithText("Season 2").performClick() }
        screen.onNodeWithContentDescription("Your score for Two Keepers").performSemanticsAction(SemanticsActions.SetProgress) { it(7f) }
        shot("all-season-two$mode")
        screen.onNodeWithText("Save 2 ratings").assertExists()
        screen.onNodeWithContentDescription("Season 2. Change the season").performClick()
        screen.onNodeWithText("Season 1").performClick()
        screen.waitForIdle()
        assertEquals("still there", 84, model.batch!!.scores["light11"])
        screen.onNodeWithText("Save 2 ratings").performClick()
        screen.waitForIdle()
        val scores = { listOf("light11", "light22").map { model.overview.score("light", it) } }
        assertEquals(listOf<Int?>(84, 70), scores())
        screen.onNodeWithText("Undo").performClick()
        assertEquals(listOf(null, 91), scores())
    }

    @Test
    fun changeTheSeasonDark() = changeTheSeason("", true)

    @Test
    fun changeTheSeasonLight() = changeTheSeason("-light", false)

    @Test
    fun theDiaryOfLongAgo() {
        var id = 100L
        fun entry(title: String, score: Int?, date: When, part: String? = null) = Entry(++id, title, part, date.day.toEpochDay(), score, exact = date.exact)
        val on = { month: Int?, day: Int? -> When.of(2024, month, day, today) }
        val entries = shift.take(8).map { entry("light", 80, on(2, null), it.id) } + listOf(
            entry("suns", 84, on(3, 9)), entry("halo", 61, on(2, 21)), entry("north", 92, on(2, 2)), entry("ferry", 73, on(null, null), seasonId(1)), entry("platform", 76, on(null, null)), entry("glass", 79, When(LocalDate.of(2023, 12, 30))),
        )
        val model = show(Library(titles, entries))
        tap("Diary")
        shot("diary-long-ago")
        screen.onNodeWithText("Some time in February").assertExists()
        screen.onNodeWithText("Some time in 2024").assertExists()
        screen.runOnIdle { model.open(titles[1]) }
        screen.waitForIdle()
        screen.runOnIdle { model.back(); model.open(titles.first { it.id == "platform" }) }
        screen.onNodeWithText("Rated in 2024").assertExists()
    }

    private fun albums(mode: String, dark: Boolean) {
        var id = 900L
        fun heard(title: String, part: String, score: Int?) = Entry(++id, title, part, day("2026-12-26"), score)
        val begun = library().entries.filter { it.title != "tide" } + listOf(heard("satellite", "satellite0", 79), heard("satellite", "satellite1", null), heard("tide", "tide11", 84), heard("tide", "tide12", 96), heard("tide", "tide13", 71))
        val model = show(library().copy(entries = begun), dark)
        screen.onNodeWithText("Still listening").assertExists()
        shot("home-albums-$mode")
        screen.runOnIdle { model.open(titles[0]) }
        shot("album-going-$mode")
        screen.onNodeWithText("Mara Veld, three of eight tracks heard").assertExists()
        screen.onNodeWithText("Average of 3 tracks").assertExists()
        screen.onNodeWithContentDescription("Rate Your Coat, My Chair").performClick()
        screen.waitForIdle()
        assertEquals("tide14", model.rating!!.part!!.id)
        screen.runOnIdle { model.cancel(); model.rate(titles[0]); model.set(90); model.save(); model.back() }
        screen.waitForIdle()
        assertEquals("rated itself, it leaves", listOf("satellite"), model.overview.listening().map { it.title.id })
    }

    @Test
    fun albumsGoOnLight() = albums("light", false)

    @Test
    fun albumsGoOnDark() = albums("dark", true)

    /** The same states as on the canvas, one after the other, only with fingers. */
    private fun filters(mode: String, dark: Boolean) {
        val model = show(dark = dark)
        screen.runOnIdle { model.choose(Tab.Library) }
        shot("filter-none-$mode")
        tap("Sort and filter")
        shot("filter-card-new-$mode")
        screen.onNodeWithText("Drama").performClick()
        screen.onNodeWithContentDescription("Lowest score").performSemanticsAction(SemanticsActions.SetProgress) { it(7f) }
        screen.onAllNodesWithText("7.0 and up").assertCountEquals(2)
        screen.onNodeWithText("Show 3 titles").assertIsDisplayed()
        shot("filter-card-$mode")
        screen.onNodeWithText("Show 3 titles").performClick()
        shot("filter-on-$mode")
        assertNull(model.sifting)
        tap("Remove Drama")
        tap("Remove 7.0 and up")
        tap("Sort and filter")
        screen.onNodeWithContentDescription("Rated").performClick()
        screen.onNodeWithText("Newest first").performClick()
        screen.onNodeWithText("Oldest first").assertIsDisplayed()
        screen.onNodeWithContentDescription("Rated").performClick()
        assertEquals("the same once more turns it round", Order(By.Rated), model.order(Which.Library))
        // Swiped away like the rating card.
        screen.onNodeWithText("Sort by").performTouchInput { swipe(center, center + Offset(0f, 700f), 200) }
        screen.waitForIdle()
        assertNull(model.sifting)
        shot("filter-sorted-$mode")
        tap("Show as a list")
        shot("filter-sorted-list-$mode")

        screen.onNodeWithText("Later").performClick()
        tap("Sort and filter")
        screen.onNodeWithContentDescription("90 min").performClick()
        shot("filter-later-$mode")
        tap("Surprise me")
        screen.waitForIdle()
        val first = model.pages.single()
        shot("filter-picked-$mode")
        screen.onNodeWithText("Another").performClick()
        shot("filter-another-$mode")
        assertEquals("not the same again, and still one step from the list", 1, model.pages.count { it != first })
        screen.runOnIdle { model.back() }
        assertNull(model.message)

        tap("Diary")
        shot("filter-diary-none-$mode")
        tap("Sort and filter")
        screen.onNodeWithText("With a note").performClick()
        shot("filter-diary-card-$mode")
        screen.runOnIdle { model.sift(null) }
        shot("filter-diary-$mode")
        tap("Show as a calendar")
        shot("filter-diary-month-$mode")
        screen.onNodeWithContentDescription("Series").performClick()
        screen.runOnIdle { model.filter(Which.Diary) { Filter(only = setOf(Only.Noted, Only.Again)) } }
        tap("Show as a list")
        screen.onNodeWithText("Nothing found").assertIsDisplayed()
        shot("filter-nothing-$mode")
    }

    @Test
    fun filtersLight() = filters("light", false)

    @Test
    fun filtersDark() = filters("dark", true)

    /** The range follows a finger, and takes the handle that is nearer. */
    @Test
    fun theRangeFollowsTheFinger() {
        val model = show()
        screen.runOnIdle { model.choose(Tab.Library); model.sift(Which.Library) }
        screen.waitForIdle()
        screen.onNodeWithContentDescription("Highest score").performTouchInput { swipe(centerRight - Offset(4f, 0f), center, 200) }
        assertEquals("three quarters", 75, model.filter(Which.Library).to)
        screen.onNodeWithContentDescription("Lowest score").performTouchInput { swipe(centerLeft + Offset(4f, 0f), center, 200) }
        assertEquals("one quarter", 25, model.filter(Which.Library).from)
        screen.onAllNodesWithText("2.5 to 7.5").assertCountEquals(2)
        assertEquals("the card stays", Which.Library, model.sifting)
        screen.onNodeWithText("Reset").performClick()
        assertEquals(Filter(), model.filter(Which.Library))
    }

    @Test
    fun filtersInLargeText() {
        val model = show(text = 1.6f)
        screen.runOnIdle { model.choose(Tab.Library); model.filter(Which.Library) { Filter(from = 70, genres = setOf("Drama")) }; model.sift(Which.Library) }
        shot("large-filter-card")
        screen.runOnIdle { model.sift(null) }
        shot("large-filter-on")
    }

    @Test
    fun theSeriesShowsTheSeasonThatWasRatedLast() {
        val model = show()
        screen.runOnIdle { model.open(titles[2], season = 1) }
        screen.waitForIdle()
        screen.runOnIdle { model.rateAll(titles[2], 1); model.seasonOfAll(2); model.setAll(titles[2].parts.last { it.season == 2 }, 80) }
        screen.waitForIdle()
        screen.runOnIdle { model.saveAll() }
        screen.waitForIdle()
        screen.onAllNodesWithText("Season 2", substring = true).onFirst().assertExists()
        screen.onAllNodesWithText("Season 1", substring = true).assertCountEquals(0)
    }

    /** What goes makes room little by little, in every list, and nothing is left where it was. */
    @Test
    fun aFilterThatGoesClosesItsPlace() {
        val model = show(dark = true)
        fun top(text: String) = screen.onAllNodesWithText(text).onFirst().fetchSemanticsNode().positionInRoot.y / screen.density.density
        fun between(from: Float, to: Float, text: String, start: () -> Unit) {
            screen.mainClock.autoAdvance = false
            start()
            val way = List(12) { screen.mainClock.advanceTimeBy(16); top(text) }
            screen.mainClock.autoAdvance = true
            screen.waitForIdle()
            assertEquals("$text ends", to, top(text), 1f)
            assertTrue("$text is on its way: $way", way.count { it > minOf(from, to) + 2 && it < maxOf(from, to) - 2 } >= 3)
        }
        screen.runOnIdle { model.choose(Tab.Diary); model.filter(Which.Diary) { Filter(only = setOf(Only.Noted, Only.Unrated)) } }
        screen.runOnIdle { model.filter(Which.Diary) { Filter() } }
        tap("Show as a calendar")
        screen.waitForIdle()
        val bare = top("December")
        // Coming: the filter isn't hidden behind the heading.
        screen.runOnIdle { model.filter(Which.Diary) { Filter(only = setOf(Only.Noted)) } }
        screen.waitForIdle()
        val full = top("December")
        assertEquals("a row of 40 with 16 around it", 56f, full - bare, 1f)
        between(full, bare, "December") { screen.runOnUiThread { model.filter(Which.Diary) { Filter() } } }
        // A little scrolling on a short page doesn't leave anything half covered.
        for (only in listOf(setOf(Only.Noted), setOf(Only.Noted, Only.Unrated))) {
            screen.runOnIdle { model.filter(Which.Diary) { Filter(only = only) } }
            screen.waitForIdle()
            screen.onAllNodes(isRoot()).onFirst().performTouchInput { swipe(center, center - Offset(0f, 100f), 600) }
            screen.mainClock.advanceTimeBy(1_500)
            screen.waitForIdle()
            val rest = full - top("December")
            assertTrue("$only $rest", rest < 1 || rest >= 55)
            shot("filter-calendar-rest-${only.size}")
        }

        screen.runOnIdle { model.filter(Which.Diary) { Filter() }; model.choose(Tab.Library) }
        screen.waitForIdle()
        val tile = top("June, Repeating")
        screen.runOnIdle { model.filter(Which.Library) { Filter(from = 50) } }
        screen.waitForIdle()
        assertEquals(56f, top("June, Repeating") - tile, 1f)
        halfway("filter-goes", 80) { screen.runOnUiThread { model.filter(Which.Library) { Filter() } } }
        assertEquals(tile, top("June, Repeating"), 1f)
    }
}
