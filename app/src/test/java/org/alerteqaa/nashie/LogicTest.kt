package org.alerteqaa.nashie

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What needs no screen to be checked. */
class LogicTest {
    private fun json(text: String): JsonObject = JsonParser.parseString(text).asJsonObject
    private fun rating(selected: Int) = (1..5).map { json("""{"label":"$it","selected":${it == selected},"action":{"type":"command","name":"rate","args":["s","2026-11-09","conduct",$it,"by"]}}""") }
    private fun valueOf(segment: JsonObject) = segment.o("action")!!.getAsJsonArray("args")[3].asInt

    @Test fun ratingSendsWhatTheServerKeeps() {
        val fair = fairRating(rating(0))
        assertEquals(listOf("ممتاز", "حسن", "يحتاج عناية"), fair.map { it.s("label") })
        assertEquals(listOf(0, 1, 2), fair.map(::valueOf))
        assertEquals("ممتاز", fair.single { it.b("selected") }.s("label"))
        assertEquals("يحتاج عناية", fairRating(rating(2)).single { it.b("selected") }.s("label"))
    }
    @Test fun otherSegmentsAreLeftAlone() {
        val attendance = listOf(json("""{"label":"حاضر","action":{"type":"command","name":"setAttendance","args":[]}}"""))
        assertEquals(attendance, fairRating(attendance))
    }
    @Test fun aTitleAloneIsNotAName() {
        assertEquals("أ. خالد", calledBy("أ.", "أ. خالد الزعبي"))
        assertEquals("الشيخ ماجد", calledBy("الشيخ", "الشيخ ماجد الشيّاب"))
        assertEquals("يوسف", calledBy("يوسف", "يوسف"))
        assertNull(calledBy(null, "طارق"))
    }
    @Test fun theChosenChildFollowsToTheOtherTabs() {
        val nav = Nav("home")
        nav.tab = "file"; nav.push(Route("day")); nav.tab = "home"
        nav.replaceParam("student", "NSH-2")
        nav.select("file")
        assertEquals(listOf(Route("file", params = mapOf("student" to "NSH-2"))), nav.stack)
        nav.select("alerts")
        assertEquals(Route("alerts"), nav.stack.single())
    }
    @Test fun aFilterOfOneTabStaysThere() {
        val nav = Nav("applications")
        nav.replaceParam("stage", "interview"); nav.select("halaqas")
        assertEquals(Route("halaqas"), nav.stack.single())
    }
    @Test fun theGardenSaysWhereEachJuzStands() {
        assertEquals("زيتون", speciesName(30)); assertEquals("عنب", speciesName(26)); assertEquals("زيتون", speciesName(25))
        assertEquals("حفظتَه، وهذه ثمرته", juzStanding(30, 1, 0.4, false))
        assertEquals("ينمو الآن، ٤٠٪ منه محفوظ", juzStanding(29, 1, 0.4, false))
        assertEquals("بذرةٌ تنتظر حفظكِ", juzStanding(28, 1, 0.4, true)); assertEquals("ينمو الآن، ٥٧٪ منه محفوظ", juzStanding(29, 1, 0.57, false))
        val scene = gardenScene(json("""{"juz":33,"part":1.4,"decor":["arch"]}"""), dark = false, still = true)
        assertEquals(30, scene.i("held")); assertEquals(1.0, scene.d("part")!!, 0.0); assertEquals(listOf("arch"), scene.strings("decor"))
    }
    @Test fun theIndexOpensEachSurahOnItsPage() {
        assertEquals(114, SURAH_PAGES.size); assertEquals(30, JUZ_PAGES.size)
        assertEquals("الكهف", SURAHS[surahAt(293)]); assertEquals("الناس", SURAHS[surahAt(604)]); assertEquals("الفاتحة", SURAHS[surahAt(1)])
    }
    @Test fun aSpanIsNamedAndPlacedAsTheServerDoes() {
        assertEquals(604, PAGE_START.size); assertEquals(567, pageOf(69013)); assertEquals(1, pageOf(1001)); assertEquals(604, pageOf(114006))
        assertEquals("الحاقة ١٣–٣٠", spanName(69, 13, 30)); assertEquals("سورة الناس", spanName(114, 1, 6)); assertEquals("الملك ٥", spanName(67, 5, 5))
        assertNull(ayahsIn(114, 1, 7)); assertNull(ayahsIn(2, 9, 3)); assertNull(ayahsIn(2, null, 3)); assertEquals(1..5, ayahsIn(2, 1, 5))
        val dollar = "$"
        val filled = substitute(json("""{"a":["s","2026-11-10",["${dollar}portion"]]}"""), mapOf("portion" to json("""{"type":"hifz"}""")))
        assertEquals("""{"a":["s","2026-11-10",[{"type":"hifz"}]]}""", filled.toString())
    }
    @Test fun aFormSaysWhatItLacksAndSendsWhatTheServerTakes() {
        val fields = listOf("""{"key":"name","label":"الاسم","kind":"text","required":true,"step":"الطالب"}""", """{"key":"juz","label":"الأجزاء","kind":"number","required":true,"max":30,"step":"الطالب"}""", """{"key":"ill","label":"حالة صحية؟","kind":"toggle","step":"الصحة"}""",
            """{"key":"what","label":"صف الحالة","kind":"multiline","required":true,"step":"الصحة","when":{"key":"ill","value":true}}""", """{"key":"phone","label":"الهاتف","kind":"phone","required":true,"step":"الأسرة"}""", """{"key":"agree","label":"نلتزم","kind":"toggle","required":true,"step":"الأسرة"}""", """{"key":"reciter","label":"القارئ","kind":"choice","number":true,"step":"الأسرة"}""").map(::json)
        assertEquals(listOf("الطالب", "الصحة", "الأسرة"), formParts(fields).map { it.first })
        assertEquals("الاسم", lacking(fields, mapOf("name" to " ")))
        assertEquals("الأجزاء", lacking(fields, mapOf("name" to "سالم", "juz" to "٣١")))
        val answers = mapOf<String, Any?>("name" to " سالم ", "juz" to "٣", "ill" to false, "what" to "قديم", "phone" to "٠٧٠٠٠٠٠٠١٠", "agree" to false, "reciter" to "12")
        assertEquals("الهاتف", lacking(fields, answers))
        assertEquals("نلتزم", lacking(fields, answers + ("phone" to "٠٧٩" + "٠٠٠٠٠٠١")))
        assertNull(lacking(fields, answers + ("phone" to "٠٧٩" + "٠٠٠٠٠٠١") + ("agree" to true)))
        assertEquals("صف الحالة", lacking(fields, mapOf("name" to "سالم", "juz" to "3", "ill" to true, "what" to "")))
        val sent = formValues(fields, answers)
        assertEquals("سالم", sent["name"]); assertEquals(3, sent["juz"]); assertEquals("", sent["what"]); assertEquals("0700000010", sent["phone"]); assertEquals(12, sent["reciter"])
    }
    @Test fun theCircleReadsTheSitting() {
        fun row(name: String, chosen: String?, mark: String?) = json("""{"id":"$name","title":"$name","avatar":{"letter":"س","girl":false}${if (mark != null) ",\"trailing\":\"$mark\"" else ""},"segments":[${listOf("حاضر", "متأخّر", "غائب").joinToString(",") { """{"label":"$it","selected":${it == chosen},"action":{"name":"setAttendance","args":[]}}""" }}]}""")
        val rows = listOf(row("سالم", "حاضر", "٩٤"), row("نبيل", "متأخّر", null), row("رامي", "غائب", null), row("أنس", null, null))
        assertEquals(listOf(Place.HEARD, Place.LATE, Place.ABSENT, Place.WAITING), seatsOf(rows)!!.map { it.place })
        // One student is a halaqa too; rows that are of no students are not one.
        assertEquals("٩٤", seatsOf(rows.take(1))!!.single().mark); assertNull(seatsOf(emptyList()))
        assertNull(seatsOf(listOf(json("""{"id":"a","title":"a"}"""), json("""{"id":"b","title":"b"}"""))))
        // Whoever asked leave for today is away, unless he came after all; a closed sitting says only who was heard.
        assertEquals(listOf(Place.HEARD, Place.LATE, Place.ABSENT, Place.AWAY), seatsOf(rows, setOf("نبيل", "أنس"))!!.map { it.place })
        assertEquals(listOf(Place.HEARD, Place.WAITING, Place.WAITING, Place.WAITING), seatsOf(rows.map { it.deepCopy().apply { remove("segments") } })!!.map { it.place })
        assertEquals("حضر اثنان من ٤، وسُمّع لواحد", rollSaid(seatsOf(rows)!!)); assertEquals("لم يُسجَّل الحضور بعد", rollSaid(seatsOf(rows.takeLast(1))!!))
        assertEquals(listOf("سالم، سُمّع له، ٩٤", "نبيل، متأخّر", "رامي، غائب", "أنس، لم يحضر بعد"), seatsOf(rows)!!.map { it.said(true) }); assertEquals("أنس", seatsOf(rows)!!.last().said(false))
        assertEquals(false, girlsIn(seatsOf(rows)!!)); assertNull("whose halaqa it is was guessed", girlsIn(emptyList()))
    }
    @Test fun everyoneHasAPlaceRoundTheRug() {
        fun seats(n: Int) = List(n) { Seat("$it", "س$it", "س", false, Place.PRESENT) }
        assertEquals(listOf(96.0), spread(1)); assertEquals(listOf(54.0, 132.0), spread(2)); assertEquals(listOf(34.0, 67.0, 111.0, 143.0), spread(4)); assertEquals(34.0, spread(5).first(), 0.01); assertEquals(143.0, spread(5).last(), 0.01)
        for (n in 1..MOST_FIGURES + 1) {
            val sat = seated(seats(n), "0"); assertEquals(n, sat.size); assertEquals("0", sat.single { it.front }.seat.id); assertEquals('m', sat.single { it.front }.piece)
            assertTrue("$n: someone sits off the rug", sat.all { it.x in -320f..320f && it.y in -160f..150f }); assertEquals(sat.map { it.y }.sorted(), sat.map { it.y })
            // One to the right and one to the left, in the order of the rows; one alone crosses over, where a side would be left the shorter.
            val (right, left) = sat.filter { !it.front }.partition { it.x > 6.5f }; assertTrue("$n", right.size - left.size in 0..1); assertTrue("$n", sat.filter { !it.front }.count { s -> (s.x > 6.5f) != (s.seat.id.toInt() % 2 == 0) } <= 1)
        }
        // Whoever comes to the front, the others keep their sides: the halaqa does not change places at every turn.
        for (n in 3..11) { val sides = (0 until n).map { front -> sidesOf(seats(n), "$front") }; for (id in 0 until n) assertTrue("$n: $id", sides.count { (right, _) -> right.any { it.id == "$id" } != (id % 2 == 0) } <= n / 2 + 1) }
        // Nine: the names of the two by the teacher over their heads, of the two at the foot under their feet; and each figure faces the rug.
        val right = seated(seats(9), "5").filter { !it.front && it.x > 6.5f }
        assertEquals(listOf(Tag.OVER, Tag.OVER, Tag.UNDER, Tag.UNDER), right.map { it.tag }); assertEquals("bdfh", right.joinToString("") { "${it.piece}" }); assertTrue(right.all { it.scale == 0.76f })
        assertTrue(seated(seats(3), null).none { it.front })
        // No name lies on another, whoever sits there and however many they are, on a rug of 336 points; and the words in its middle end before the names beside them.
        val k = 652f / 336f
        for (n in 1..MOST_FIGURES + 1) for (points in listOf(38f, 52f, 78f)) for (front in listOf(null, "0")) {
            if (front == null && n > MOST_FIGURES) continue
            val plates = seated(seats(n), front).filter { !it.front }.map { plateOf(it, points, k) }
            for (a in plates.indices) for (b in 0 until a) { val one = plates[a]; val two = plates[b]; assertTrue("$n of $points: two names lie on each other", kotlin.math.abs(one.x - two.x) >= (one.wide + two.wide) / 2 - 1f || kotlin.math.abs(one.top - two.top) >= NAME_HIGH * k - 1f) }
            assertTrue(plates.all { kotlin.math.abs(it.x) + it.wide / 2 <= 342.5f }); assertTrue(middleRoom(plates, -84f, -47f, k, 181f) >= 60f)
        }
        for (n in listOf(11, 19, 28)) { val rim = rim(n); assertEquals(n, rim.size); val steps = rim.zipWithNext { a, b -> kotlin.math.hypot(a.first - b.first, a.second - b.second) }; assertTrue("$n beads are not even", steps.max() < steps.min() * 1.15f) }
    }

    /* ——— 1.4.0: what the phone does by itself ——— */
    private fun text(role: String, file: String): String = javaClass.classLoader!!.getResource("screens/$role/$file")!!.readText()
    private fun saved(role: String, key: String): JsonObject = json(text(role, json(text(role, "index.json")).get(key).asString))
    private fun blocks(role: String, key: String) = saved(role, key).o("screen")!!.a("blocks")
    private val book by lazy { Finder.read(java.io.File("src/main/assets/words.txt").readLines()) }
    private fun find(text: String) = Finder.search(book, text)

    @Test fun everyAyahHasItsLineAndItsPage() {
        assertEquals(6236, book.size); assertEquals(6236, codesOf(1001, 114006).size)
        assertEquals(codesOf(1001, 114006), (1..604).flatMap { codesOn(it) })
        assertEquals(codesOf(18054, 18061), listOf(18054, 18055, 18056, 18057, 18058, 18059, 18060, 18061))
        assertEquals(listOf(71028, 72001, 72002), codesOf(71028, 72002))
        assertEquals("نوح ٢٨ – الجن ٢", passageName(71028, 72002)); assertEquals("الكهف ٥٤–٦١", passageName(18054, 18061)); assertEquals("سورة الفاتحة", passageName(1001, 1007)); assertEquals("الفيل – قريش", passageName(105001, 106004))
        assertEquals("الكهف", SURAHS[surahOf(300)])
    }
    @Test fun aWordOfAnAyahIsFound() {
        assertEquals(31, find("فبأي آلاء ربكما تكذبان").size)
        find("إبراهيم").let { found -> assertEquals(69, found.size); assertEquals(58, found.count { it.exact }) }
        assertEquals(2255, find("الله لا إله إلا هو الحي القيوم لا تأخذه").single().code)
        find("ألم يروا إلى الطير").single().let { assertEquals(16079, it.code); assertEquals(1..4, it.from..it.to); assertEquals(275, pageOf(it.code)) }
        // Written as people write, not as the mushaf prints.
        assertEquals(89, find("يا أيها الذين آمنوا").size); assertTrue(find("الليل").size > 60); assertTrue(find("والليل إذا يغشى").any { it.code == 92001 }); assertTrue(find("شيئا").size > 60)
        for (word in listOf("يا موسى", "الرؤيا", "هنيئا مريئا", "داوود", "ها أنتم", "يسأل", "الصلاة", "السماوات", "الرحمن", "يسألونك", "العالمين", "التوراة")) assertTrue(word, find(word).isNotEmpty())
        assertTrue(find("ا").isEmpty()); assertTrue(find("   ").isEmpty()); assertTrue(find("ظظظظ").isEmpty())
        assertEquals("في آيةٍ واحدة", ayahsSaid(1, false)); assertEquals("في آيتين", ayahsSaid(2, false)); assertEquals("في ٣ آيات", ayahsSaid(3, false)); assertEquals("في ١٢ آيةً", ayahsSaid(12, false)); assertEquals("في ٣٠٠ آيةً أو أكثر", ayahsSaid(300, true))
    }
    @Test fun aPlaceMayBeWrittenInstead() {
        for (text in listOf("البقرة ٢٥٥", "البقرة آية ٢٥٥", "البقرة، الآية ٢٥٥", "2:255", "٢:٢٥٥")) assertEquals(text, 2255, Finder.place(text)[0].verse)
        assertEquals(293, Finder.place("الكهف")[0].page); assertEquals(300, Finder.place("صفحة ٣٠٠")[0].page); assertEquals(518, Finder.place("سورة ق")[0].page)
        assertEquals("الكهف، الآية ١٠", Finder.place("الكهف ١٠")[0].label); assertEquals(82, Finder.place("جزء ٥")[0].page)
        assertEquals(listOf("صفحة ٥", "الجزء ٥"), Finder.place("٥").map { it.label })
        assertTrue(Finder.place("99999999999999").isEmpty()); assertTrue(Finder.place("الكهف ٩٠٠").isEmpty()); assertTrue(Finder.place("صفحة ٦٠٥").isEmpty())
    }
    @Test fun aPageIsMarkedAndLifted() {
        val one = Marks.turned(emptyList(), 300, 1L); assertEquals(listOf(300), one.map { it.page })
        val two = Marks.turned(one, 5, 2L); assertEquals(listOf(5, 300), two.map { it.page }); assertEquals(listOf(300), Marks.turned(two, 5, 3L).map { it.page })
        assertEquals(60, (1..70).fold(emptyList<Mark>()) { marks, page -> Marks.turned(marks, page, page.toLong()) }.size)
        val back = Marks.read(Marks.written(two)); assertEquals(listOf(5, 300), back.map { it.page }); assertEquals(2L, back[0].at)
        assertTrue(Marks.read("not json").isEmpty()); assertTrue(Marks.read(null).isEmpty())
    }
    @Test fun theReminderRingsAtItsNextTimeAndOnce() {
        val zone = java.time.ZoneId.of("Asia/Amman"); fun at(day: Int, hour: Int, minute: Int = 0) = java.time.ZonedDateTime.of(2026, 12, day, hour, minute, 0, 0, zone)
        // 27 December 2026 is a Sunday.
        assertEquals(at(27, 17), Remind.next(at(27, 9), (1..7).toSet(), 17 * 60)); assertEquals(at(28, 17), Remind.next(at(27, 17), (1..7).toSet(), 17 * 60))
        assertEquals(at(30, 17, 30), Remind.next(at(27, 9), setOf(3), 17 * 60 + 30)); assertNull(Remind.next(at(27, 9), emptySet(), 17 * 60))
        // The same day again, a week away.
        assertEquals(java.time.ZonedDateTime.of(2027, 1, 3, 17, 0, 0, 0, zone), Remind.next(at(27, 18), setOf(7), 17 * 60))
        val plan = Reminder(true, (1..7).toSet(), 17 * 60); val five = at(27, 17).toInstant().toEpochMilli()
        assertEquals(five, Remind.due(at(27, 17, 1), plan, 0L)); assertEquals(five, Remind.due(at(27, 18), plan, five - 1))
        assertNull("it rang twice", Remind.due(at(27, 17, 2), plan, five)); assertNull("it rang hours late", Remind.due(at(27, 21), plan, 0L)); assertNull(Remind.due(at(27, 17, 1), Reminder(false, plan.days, plan.minute), 0L))
        assertEquals("٥:٠٠ م", hourSaid(17 * 60)); assertEquals("١٢:٠٥ م", hourSaid(12 * 60 + 5)); assertEquals("١٢:٣٠ ص", hourSaid(30)); assertEquals("٧:٠٠ ص", hourSaid(7 * 60))
        assertEquals("يرنّ اليوم", ringsSaid(at(27, 9), at(27, 17))); assertEquals("يرنّ غداً", ringsSaid(at(27, 18), at(28, 17))); assertEquals("يرنّ يوم الأربعاء", ringsSaid(at(27, 18), at(30, 17)))
    }
    @Test fun theReminderSaysThePortion() {
        val girl = Outside.faceOf(saved("student-girl", "today"))
        assertEquals("وِردكِ ينتظركِ" to "الكهف ٥٤–٦١", Remind.words(girl)); assertEquals("وِردك ينتظرك" to "دقائق قليلة تكفي.", Remind.words(Outside.faceOf(saved("student", "today")))); assertEquals("وِردك ينتظرك" to "دقائق قليلة تكفي.", Remind.words(null))
        assertEquals("حلقتك تنتظرك" to "راجع المقرّر قبل اللقاء.", Remind.words(Outside.faceOf(saved("teacher", "today")))); assertEquals("وِرد اليوم ينتظركم" to "دقائق قليلة تكفي.", Remind.words(Outside.faceOf(saved("parent", "home"))))
        assertEquals("ذكّرني بوِردي", Remind.ask(saved("student", "home").o("shell"))); assertEquals("ذكّريني بوِردي", Remind.ask(saved("student-girl", "home").o("shell"))); assertEquals("ذكّرني بوِرد ابني", Remind.ask(saved("parent", "home").o("shell"))); assertEquals("ذكّرني بالحلقة", Remind.ask(saved("teacher", "home").o("shell")))
    }
    @Test fun theReminderKeepsQuietOnceTheWirdIsFinished() {
        val zone = java.time.ZoneId.of("Asia/Amman"); fun at(day: Int, hour: Int, minute: Int = 0) = java.time.ZonedDateTime.of(2026, 12, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()
        val due = at(30, 17); fun quiet(face: JsonObject?, kept: Long = at(30, 12)) = Remind.finished(face, kept, due)
        fun hers(change: (JsonObject) -> Unit) = Outside.faceOf(saved("student-girl", "today").also { d -> change(d.o("screen")!!.a("blocks").first { it.s("type") == "steps" }) })
        fun stepped(n: Int) = hers { steps -> steps.a("steps").forEachIndexed { i, step -> step.addProperty("state", if (i < n) "done" else "next") } }
        assertFalse(quiet(hers { })); assertFalse(quiet(stepped(2))); assertTrue(quiet(stepped(3))); assertFalse(quiet(null))
        val ready = hers { it.addProperty("ready", "أنتِ مستعدّة، بارك الله فيكِ") }; assertTrue(quiet(ready))
        // Read at home with no steps: the only word there is of a matn, whose steps are none.
        assertTrue(quiet(hers { it.o("secondary")!!.addProperty("done", true) })); assertTrue(quiet(hers { it.add("steps", com.google.gson.JsonArray()); it.o("secondary")!!.addProperty("done", true) })); assertFalse(quiet(hers { it.add("steps", com.google.gson.JsonArray()) }))
        // Only the same day of Amman's: from its midnight, wherever the phone is.
        assertFalse("kept yesterday", quiet(ready, at(29, 23, 59))); assertTrue(quiet(ready, at(30, 0, 1)))
        // Heard today: finished when nothing is left to prepare, and not when the next portion waits.
        fun his(blocks: String) = Outside.faceOf(json("""{"shell":{"home":"today","tabs":[{"id":"today"},{"id":"mushaf"}]},"screen":{"id":"today","blocks":[$blocks]}}"""))
        val next = """{"type":"steps","eyebrow":"استعدّ للقاء الأحد","title":"الملك ١–٥","steps":[{"label":"استمع","state":"now"}]}"""
        assertTrue(quiet(his("""{"type":"verdict"}"""))); assertFalse(quiet(his("""{"type":"verdict"},$next"""))); assertFalse(quiet(his("""{"type":"empty","icon":"book"}""")))
        // The parent of one child, once the child was heard and nothing is left for home; of two, it still rings. The teacher's always does.
        fun home(blocks: String) = Outside.faceOf(json("""{"shell":{"home":"home","tabs":[{"id":"home"},{"id":"alerts"}]},"screen":{"id":"home","blocks":[$blocks]}}"""))
        val need = """{"type":"note","icon":"listen","text":"يراجع الملك ١–٥","action":{"label":"سمّعوا له في البيت","action":{"type":"recite","target":{"label":"الملك ١–٥"}}}}"""
        assertFalse(quiet(Outside.faceOf(saved("parent", "home")))); assertTrue(quiet(home("""{"type":"verdict"}"""))); assertFalse(quiet(home("""{"type":"verdict"},$need"""))); assertFalse(quiet(home("""{"type":"kids","items":[{"name":"بشر","selected":true},{"name":"لينا"}]},{"type":"verdict"}""")))
        assertFalse(quiet(Outside.faceOf(saved("teacher", "today"))))
        // The day after, it rings and does not name what was already read.
        assertEquals("وِردكِ ينتظركِ" to "دقائق قليلة تكفي.", Remind.words(ready)); assertEquals("وِردكِ ينتظركِ" to "الكهف ٥٤–٦١", Remind.words(stepped(2)))
    }
    @Test fun newsIsWhatGrewSinceItWasSeen() {
        val home = News.counts(saved("parent", "home")); assertEquals(1, home["tab:home"]); assertEquals(0, home["tab:file"]); assertNull(home["wait:home"])
        assertTrue(News.grew(home + ("tab:home" to 0), home)); assertFalse(News.grew(home, home)); assertFalse("it was read elsewhere", News.grew(home + ("tab:home" to 3), home)); assertFalse("never looked at before", News.grew(emptyMap(), home))
        // The family's notices: all of them new, some of them, and none.
        val rows = """{"type":"rows","rows":[{"id":"a"},{"id":"b"}]}"""; val seenButton = """{"type":"buttons","items":[{"label":"علّمها مقروءة","action":{"type":"command","name":"markSeen","args":[]}}]}"""
        fun notices(blocks: String): Int? = News.counts(json("""{"screen":{"id":"alerts","blocks":[$blocks]}}"""))["wait:alerts"]
        assertEquals(2, notices("$rows,$seenButton")); assertEquals(0, notices(rows)); assertEquals(1, notices("""{"type":"section","title":"الجديد"},{"type":"rows","rows":[{"id":"c"}]},{"type":"section","title":"السابق"},$rows,$seenButton"""))
        // The teacher's tabs carry no number: what waits for them on their own screen is counted, for each halaqa by itself.
        assertEquals(5, News.counts(saved("teacher", "today"))["wait:today:h-asim"]); assertEquals(0, News.counts(saved("teacher", "today|halaqa=h-nafi"))["wait:today:h-nafi"])
        assertTrue(News.quiet(22 * 60 + 30)); assertTrue(News.quiet(3 * 60)); assertFalse(News.quiet(6 * 60 + 30)); assertFalse(News.quiet(22 * 60 + 29))
    }
    @Test fun theHarvestIsReadFromTheScreens() {
        assertEquals(listOf("٤ أجزاء", "١٤٦ ثمرةً", "١١ وساماً", "البذرة"), gatheredIn(blocks("student", "garden")).map { it.said })
        gatheredIn(blocks("student-girl", "garden")).let { hers -> assertEquals(listOf("١٥ جزءاً", "١٤٢ ثمرةً", "٨ أوسمة", "البذرة"), hers.map { it.said }); assertEquals("حفظتِ من كتاب الله", hers[0].top); assertEquals("و٩٠٪ من الجزء الذي بعده", hers[0].sub) }
        gatheredIn(blocks("parent", "file")).let { his -> assertEquals(listOf("٤ أجزاء", "٩٤٪", "٨٥ من ١٠٠", "٧ لقاءات"), his.map { it.said }); assertEquals("و٤٧٪ من الجزء ٥", his[0].sub); assertEquals(0.94f, his[1].share, 0.001f) }
        val book = harvestOf("ملف بشر", blocks("parent", "file"))!!; assertEquals("بشر", book.s("name")); assertTrue(book.b("parent")); assertFalse(book.b("girl"))
        assertEquals("حصاد بشر", harvestLine("ملف بشر", blocks("parent", "file"))!!.a("rows")[0].s("title")); assertEquals("حصادي", harvestLine(null, blocks("student", "garden"))!!.a("rows")[0].s("title"))
        // The share is the one the file itself shows, not one less by a rounding of the machine's.
        assertEquals("و٥٧٪ من الجزء ٣", gatheredIn(listOf(json("""{"type":"stats","items":[{"label":"الأجزاء","value":"٢"}]}"""), json("""{"type":"meter","label":"نحو الجزء ٣","value":57,"max":100}""")))[0].sub)
        // Nothing yet, and one thing only, are no book.
        assertNull(harvestOf(null, blocks("student", "today"))); assertNull(harvestOf(null, listOf(json("""{"type":"garden","juz":0,"part":0.4,"wallet":"٠ ثمرة","rank":""}"""))))
        assertEquals(listOf("جزءٌ واحد", "ثمرتان", "وسامٌ واحد"), gatheredIn(listOf(json("""{"type":"garden","juz":1,"wallet":"ثمرتان","rank":""}"""), json("""{"type":"rows","rows":[{"id":"medals","sub":"وسامٌ واحد"}]}"""))).map { it.said })
    }
    @Test fun oneTouchMarksWhoeverHasNoMark() {
        val today = blocks("teacher", "today"); val roll = today.first { b -> b.s("type") == "rows" && seatsOf(b.a("rows")) != null }.a("rows")
        // One is present and one is late: only the third is touched, and with his own command.
        val waiting = unmarked(roll); assertEquals(listOf("كريم"), waiting.map { it.name }); assertEquals("setAttendance", waiting[0].command.s("name")); assertEquals("present", waiting[0].command.getAsJsonArray("args")[2].asString)
        assertEquals(2, unmarked(blocks("teacher", "today|halaqa=h-nafi").first { b -> b.s("type") == "rows" }.a("rows")).size)
        val head = faster(today).first { it.s("type") == "section" && it.s("title") == "الحضور" }.o("action")!!; assertEquals("حضر الكلّ", head.s("label")); assertEquals("everyone", head.o("action")!!.s("type")); assertEquals(listOf("NSH-1016"), head.o("action")!!.a("items").map { it.s("id") })
        // Shown at once as present, and then the button has nothing left to do.
        val ahead = marked(today, setOf("NSH-1016")); assertEquals(0, unmarked(ahead.first { b -> b.s("type") == "rows" && seatsOf(b.a("rows")) != null }.a("rows")).size); assertNull(faster(ahead).first { it.s("title") == "الحضور" }.o("action"))
        assertEquals(1, unmarked(roll).size)   // the server's own answer is untouched
        // Whoever asked leave for today is not made present, nor whoever was already heard.
        assertEquals(setOf("NSH-1004"), onLeave(today)); assertEquals(0, unmarked(roll, setOf("NSH-1016")).size); assertEquals(0, unmarked(listOf(roll[2].deepCopy().apply { addProperty("trailing", "٩٤") })).size)
        // What puts them back is offered only when the server offers it for every one.
        assertTrue(takenBack(today, listOf("NSH-1004"))!!.single().command.getAsJsonArray("args")[2].isJsonNull); assertNull(takenBack(today, listOf("NSH-1016"))); assertNull(takenBack(today, listOf("NSH-1004", "NSH-1016"))); assertNull(takenBack(today, emptyList())); assertNull("one marked late since would lose that mark", takenBack(today, listOf("NSH-1001")))
        fun came(n: Int, girl: Boolean) = cameSaid(List(n) { Errand("$it", "$it", girl, JsonObject()) })
        assertEquals("حضر ٨", came(8, false)); assertEquals("حضر اثنان", came(2, false)); assertEquals("حضرت ٨", came(8, true)); assertEquals("حضرت واحدة", came(1, true))
    }
    @Test fun oneTouchApprovesThePlansThatWait() {
        val plan = blocks("teacher", "plan"); val head = faster(plan).first { it.s("title") == "ينتظر اعتمادك" }.o("action")!!
        assertEquals("اعتمد الكلّ (٤)", head.s("label")); assertEquals("اعتماد مقرّر ٤ طلاب؟", head.o("action")!!.o("confirm")!!.s("title")); assertEquals(4, head.o("action")!!.a("items").size); assertTrue(head.o("action")!!.a("items").all { it.o("command")!!.s("name") == "approvePlans" })
        // A single plan keeps its own button, and other screens are left as they came.
        assertEquals(1, approvable(plan.first { it.s("type") == "rows" }.a("rows").take(1)).size); assertEquals(blocks("parent", "file"), faster(blocks("parent", "file"))); assertEquals(blocks("teacher", "halaqa"), faster(blocks("teacher", "halaqa")))
    }
    @Test fun theWidgetSaysWhatIsTrueToday() {
        val girl = Outside.told(Outside.faceOf(saved("student-girl", "today")), true); assertEquals("مقرّر اليوم", girl.head); assertEquals("الكهف ٥٤–٦١", girl.line); assertEquals("أمامكِ ٣ خطوات", girl.note); assertEquals(0f, girl.share!!, 0f)
        assertEquals("خطوتان من ٣", Outside.stepsSaid(2, 3, false)); assertEquals("خطوةٌ من ٣", Outside.stepsSaid(1, 3, false)); assertEquals("أتممت خطواتك", Outside.stepsSaid(3, 3, false))
        assertEquals("المقرّر", Outside.told(Outside.faceOf(saved("student", "today")), true).head)
        val parent = Outside.told(Outside.faceOf(saved("parent", "home")), true); assertEquals("بشر", parent.line); assertEquals(listOf("الحضور" to "حضر", "تقرير اليوم" to "لم يصل بعد"), parent.pairs)
        val teacher = Outside.told(Outside.faceOf(saved("teacher", "today")), true); assertEquals("سالم", teacher.line); assertEquals("حضر ٢ من ٣", teacher.note)
        // Yesterday's roll is not told as today's; other screens change nothing; and with no one signed in it asks them in.
        assertTrue(Outside.told(Outside.faceOf(saved("parent", "home")), false).pairs.isEmpty()); assertNull(Outside.faceOf(saved("parent", "file"))); assertEquals("ادخل من التطبيق", Outside.told(null, true).line)
        assertEquals("لم يُسجَّل حضورٌ بعد", Outside.told(json("""{"role":"staff","head":"التالي في الدور","line":"سالم","done":0,"of":12}"""), true).note)
        // On a day with no sitting the next one is named, and no one is counted as missing from it.
        Outside.told(Outside.faceOf(json("""{"shell":{"home":"today","tabs":[{"id":"today"}]},"screen":{"id":"today","blocks":[{"type":"stats","items":[{"label":"حضر","value":"٠","of":"٣"}]},{"type":"note","icon":"calendar","title":"اللقاء القادم الأربعاء"}]}}""")), true).let { assertEquals("اللقاء القادم", it.head); assertEquals("الأربعاء", it.line); assertEquals("", it.note) }
    }
    @Test fun countsAndDaysAreSaidAsArabicSaysThem() {
        assertEquals("ثانيتان", secondsSaid(2)); assertEquals("٤٢ ثانيةً", secondsSaid(42)); assertEquals("دقيقةٌ واحدة", secondsSaid(60)); assertEquals("٣ دقائق و٥ ثوانٍ", secondsSaid(185))
        val zone = java.time.ZoneId.of("Asia/Amman"); val today = java.time.LocalDate.of(2026, 12, 27); fun on(day: Int) = java.time.ZonedDateTime.of(2026, 12, day, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals("اليوم", daySaid(on(27), today, zone)); assertEquals("أمس", daySaid(on(26), today, zone)); assertEquals("قبل يومين", daySaid(on(25), today, zone)); assertEquals("قبل ٧ أيام", daySaid(on(20), today, zone)); assertEquals("١ كانون الأول", daySaid(on(1), today, zone))
    }
    @Test fun aSurahKeptOnThePhoneIsReadAsTheNetworkGivesIt() {
        val file = json("""{"audio_url":"https://x/114.mp3","verse_timings":[{"verse_key":"114:1","timestamp_from":0,"timestamp_to":7990,"segments":[[1,0,970],[2,970,2490],[3]]},{"verse_key":"114:2","timestamp_from":7990,"timestamp_to":9000,"segments":null}]}""")
        val surah = reciterOf(file, "file:///114.mp3"); assertEquals(setOf(1, 2), surah.ayahs.keys); assertEquals(2, surah.ayahs[1]!!.words.size); assertEquals(970L, surah.ayahs[1]!!.words[1].second); assertTrue(surah.ayahs[2]!!.words.isEmpty())
        assertEquals(Triple(18054, 18061, 6), Shelf.portionIn(saved("student-girl", "mushaf"))); assertEquals(Triple(18054, 18061, 6), Shelf.portionIn(saved("student-girl", "today"))); assertNull(Shelf.portionIn(saved("student", "mushaf"))); assertNull(Shelf.portionIn(saved("teacher", "today")))
    }

    /* ——— 1.5.0: the homes, the games and the teacher's tools ——— */
    private val sunday = java.time.LocalDate.of(2026, 12, 27)
    private fun block(role: String, key: String, type: String) = blocks(role, key).first { it.s("type") == type }
    private fun after(role: String, key: String, title: String) = blocks(role, key).let { all -> all[all.indexOfFirst { it.s("title") == title } + 1] }

    @Test fun aHomeLosesNothingOfWhatTheServerSends() {
        val more = json("""{"type":"trend","label":"جديد","points":[1,2]}"""); val head = json("""{"type":"section","title":"قسمٌ جديد"}"""); val rows = json("""{"type":"rows","rows":[{"id":"x","title":"سطرٌ جديد"}]}""")
        val pack = Pack(blocks("student-girl", "today") + listOf(head, rows, more))
        assertEquals("لينا", pack.one("hero")!!.s("name")); assertEquals(2, pack.part("أنشطة الأسبوع")!!.rows.size); assertEquals(2, pack.part("حلقتي", "mates")!!.body.a("items").size); assertNull(pack.part("حلقتي", "mates")); assertNull(pack.one("verdict")); assertEquals("الكهف ٥٤–٦١", pack.one("steps")!!.s("title"))
        // What no one asked for is left, whole and in its order.
        assertEquals(listOf(head, rows, more), pack.rest())
        assertNull("a heading was taken without its rows", Pack(listOf(head, more)).part("قسمٌ جديد"))
    }
    @Test fun theDayIsTheServersOwn() {
        assertEquals(sunday, dayNamed("الأحد ٢٧ كانون الأول ٢٠٢٦")); assertEquals(java.time.LocalDate.of(2027, 5, 3), dayNamed("الاثنين ٣ أيار ٢٠٢٧")); assertNull(dayNamed("الأحد")); assertNull(dayNamed(null)); assertNull(dayNamed("الأحد ٣١ شباط ٢٠٢٧"))
        assertEquals("الأحد ٢٧ كانون الأول", dayLine("الأحد ٢٧ كانون الأول ٢٠٢٦")); assertEquals("الأحد ٢٧ كانون الأول", dayLine("الأحد ٢٧ كانون الأول"))
        assertEquals(0, daysOn("اليوم", sunday)); assertEquals(2, daysOn("الثلاثاء", sunday)); assertEquals("the same day of the week is a week away", 7, daysOn("الأحد", sunday)); assertNull(daysOn("بعد غد", sunday))
    }
    @Test fun theWeekSaysWhatIsComing() {
        val hero = block("student-girl", "today", "hero"); val circle = circleIn(blocks("student-girl", "today").first { it.s("title") == "حلقتي" }.s("sub"))!!; val activities = after("student-girl", "today", "أنشطة الأسبوع").a("rows")
        assertEquals("حلقة عائشة · أ. دانا الافتراضي", circle.line); assertEquals("اليوم", circle.day)
        val dues = agendaOf(hero.s("text"), circle, true, false, activities, sunday)
        assertEquals(listOf("اليوم" to "حلقتكِ في قاعة الهدى", "اليوم" to "أساسيات الإسعافات الأولية", "الثلاثاء" to "جلسة: صحبة القرآن طول العمر"), dues.map { it.day to it.what }); assertEquals("مع أ. دانا الافتراضي", dues[0].where)
        // With no meeting today the next one is said; a lesson with no day of its own is last; what the sky has said is not said again.
        val lesson = json("""{"id":"l","title":"شاهد: أحكام النون","sub":"درسٌ مصوّر","icon":"play","action":{"type":"video"}}""")
        val later = agendaOf(null, Circle("حلقة عاصم", "الاثنين", "الشيخ فارس"), false, false, listOf(lesson) + activities, sunday); assertEquals(listOf("اليوم", "الاثنين", "الثلاثاء", ""), later.sortedBy { daysOn(it.day, sunday) ?: 99 }.map { it.day }); assertEquals("حلقتك", later[0].what); assertEquals("مع الشيخ فارس", later[0].where); assertEquals("play", later.last().icon)
        assertEquals(2, agendaOf(hero.s("text"), circle, true, true, activities, sunday).size)
        assertEquals(mapOf(0 to "halaqa", 2 to "flag"), weekMarks(setOf("اليوم"), activities, sunday)); assertEquals(mapOf(0 to "flag", 1 to "halaqa", 2 to "flag"), weekMarks(setOf("الاثنين"), activities, sunday))
        assertEquals("قرأتَ الخميس والسبت. حلقتك اليوم. نشاطٌ الثلاثاء", weekSaid(listOf(-3, -1), mapOf(0 to "halaqa", 2 to "flag"), sunday, false))
        assertEquals("حلقتك اليوم" to "في القاعة ١، مع الشيخ فارس النموذجي", meetingSplit(block("student", "today", "hero").s("text"))); assertNull(meetingSplit("لا لقاء")); assertNull(meetingSplit(null))
    }
    @Test fun aDayHeReadOnIsNotTakenFromTheStepsAlreadyDone() {
        fun hers(change: (JsonObject) -> Unit) = saved("student-girl", "today").also { d -> change(d.o("screen")!!.a("blocks").first { it.s("type") == "steps" }) }
        assertNull(ReadDays.saidBy(hers { })); assertNull("the practice of two days ago was counted as today's", ReadDays.saidBy(hers { s -> s.a("steps").forEach { it.addProperty("state", "done") }; s.addProperty("ready", "أنتِ مستعدّة") }))
        assertEquals(sunday, ReadDays.saidBy(hers { it.o("secondary")!!.addProperty("done", true) })); assertNull(ReadDays.saidBy(saved("teacher", "today"))); assertNull(ReadDays.saidBy(saved("student", "garden")))
        assertEquals(setOf("2026-12-27"), ReadDays.read("2026-12-27,x,")); assertTrue(ReadDays.read(null).isEmpty())
    }
    @Test fun aPortionIsFoundByItsName() {
        for (span in listOf(48001..48005, 18054..18061, 71028..72002, 105001..106004, 67005..67005, 3195..4006, 18109..19016)) assertEquals(passageName(span.first, span.last), span, passageIn(passageName(span.first, span.last)))
        for (s in 1..114) assertEquals(s * 1000 + 1..s * 1000 + AYAH_COUNTS[s - 1], passageIn(spanName(s, 1, AYAH_COUNTS[s - 1])))
        for (name in listOf("تحفة الأطفال ٢٤–٢٥", "الجزرية، البيت ٥", "الملك ٩٠", "الملك ٥–٣", "", "النبأ – ؟")) assertNull(name, passageIn(name)); assertNull(passageIn(null))
        val sources = sourcesIn(challengeRoute(block("student-girl", "today", "steps")).native); assertEquals(listOf("حفظ" to 18054..18061, "مراجعة" to 18109..19016), sources.map { it.kind to it.passage })
        // Once every step is done the server sends no action: the portion is known by its name alone.
        assertEquals(18054..18061, sourcesIn(challengeRoute(block("student-girl", "today", "steps").apply { remove("primary"); remove("items") }).native).single().passage); assertTrue(sourcesIn(challengeRoute(null).native).isEmpty())
    }
    @Test fun theFamilysSentenceIsTrue() {
        val stats = block("parent", "home", "stats"); fun came(word: String) = stats.deepCopy().apply { a("items")[0].addProperty("value", word) }
        val heard = json("""{"type":"verdict","big":"٩٥","title":"ممتاز مرتفع · ٥ علامات"}"""); val absence = json("""{"type":"note","tone":"warn","title":"غاب بشر الأحد","text":"أخبروا المعلّم بالسبب بضغطتين."}""")
        assertEquals("حضر اليوم، وتقريره لم يصل بعد.", sentenceOf(stats, null, null, false).text); assertEquals("حضرت اليوم، وتقريرها لم يصل بعد.", sentenceOf(came("حضرت"), null, null, true).text)
        sentenceOf(stats, heard, null, false).let { assertEquals("حضر اليوم، ودرجته ٩٥: ممتاز مرتفع، ٥ علامات.", it.text); assertEquals("٩٥", it.bold) }
        // With the marks hidden, the figure beside it is of slips and is never said as a mark.
        sentenceOf(stats, heard.deepCopy().apply { remove("big") }, null, false).let { assertEquals("حضر اليوم. ممتاز مرتفع، ٥ علامات.", it.text); assertNull(it.bold) }
        sentenceOf(came("غاب"), null, absence, false).let { assertEquals("غاب بشر الأحد. أخبروا المعلّم بالسبب بضغطتين.", it.text); assertTrue(it.ofAbsence) }; assertFalse(sentenceOf(stats, null, absence, false).ofAbsence)
        assertEquals("غابت اليوم.", sentenceOf(came("غابت"), null, null, true).text); assertEquals("مستأذنٌ اليوم.", sentenceOf(came("مستأذن"), null, null, false).text); assertEquals("لم يُسجَّل حضورها اليوم بعد.", sentenceOf(came("لم يُسجّل الحضور بعد"), null, null, true).text); assertEquals("لا لقاء اليوم.", sentenceOf(null, null, null, false).text)
        assertEquals("التدقيق الأولي: نراجع البيانات", stageSaid(json("""{"items":[{"label":"استلام الطلب","state":"done"},{"label":"التدقيق الأولي","state":"now","text":"نراجع البيانات"}]}"""), null).text); assertEquals("الطلب مغلق", stageSaid(json("""{"items":[]}"""), "الطلب مغلق").text)
        // A son or a daughter: by what the server says, and never guessed.
        val leave = blocks("parent", "home").flatMap { it.a("rows") }.first { it.s("id") == "leave" }
        assertEquals(false, daughterIn(null, leave, null)); assertEquals(true, daughterIn(json("""{"girl":true}"""), leave, null)); assertEquals(true, daughterIn(null, json("""{"sub":"لن تحضر لقاءً قادماً؟"}"""), null)); assertNull(daughterIn(null, null, null))
    }
    @Test fun whatStandsBesideTheFamilysHomeIsRead() {
        assertEquals("أحسن اليوم، ونوصي بإعادة المراجعة مرّتين." to "الآن", wordIn(saved("parent", "alerts").o("screen"), "بشر")); assertNull(wordIn(saved("parent", "alerts").o("screen"), "لينا")); assertNull(wordIn(null, "بشر"))
        val days = meetingsIn(saved("parent", "notebook").o("screen"), sunday); assertEquals(listOf("٩٣", "٩١", "٨٦", "٩٢", "٩٥"), days.before.map { it.s("trailing") }); assertEquals("2026-12-27", days.today!!.s("id")); assertEquals(3, meetingsIn(saved("parent", "notebook").o("screen"), sunday, 3).before.size)
        assertTrue(meetingsIn(null, sunday).before.isEmpty()); assertNull(meetingsIn(null, null).today)
        assertEquals("طلبٌ واحدٌ بانتظاركم", waitingSaid(1)); assertEquals("طلبان بانتظاركم", waitingSaid(2)); assertEquals("٣ طلباتٍ بانتظاركم", waitingSaid(3)); assertEquals("٢٤ طلباً بانتظاركم", waitingSaid(24))
        assertEquals(3 to 10, placesIn("٣/١٠")); assertNull(placesIn("٣")); assertNull(placesIn(null))
        val roll = after("teacher", "today", "الحضور").a("rows"); val touched = touchedRoll(roll, mapOf("NSH-1016" to "حاضر", "NSH-1004" to "حاضر"))
        assertEquals(listOf(Place.WAITING, Place.LATE, Place.PRESENT), seatsOf(touched)!!.map { it.place }); assertEquals("the server's own answer was changed", Place.WAITING, seatsOf(roll)!!.last().place)
    }
    @Test fun theDrawIsFair() {
        val pool = listOf("a", "b", "c", "d")
        for (seed in 0..30) {
            val random = kotlin.random.Random(seed); var drawn = emptyList<String>(); val said = ArrayList<String>()
            repeat(12) { val (who, now) = lot(pool, drawn, random)!!; assertTrue("$who twice running", who != said.lastOrNull()); said += who; drawn = now }
            // Everyone once before anyone twice.
            assertEquals(pool, said.take(4).sorted())
        }
        assertEquals("a", lot(listOf("a"), listOf("a"), kotlin.random.Random(1))!!.first); assertNull(lot(emptyList(), listOf("a"), kotlin.random.Random(1)))
        assertEquals(9, passes(pool, "c").size); assertEquals("c", passes(pool, "c").last()); assertTrue(passes(pool, "c").zipWithNext().all { (x, y) -> x != y })
        // Present or late, with something to recite, and not heard yet.
        val roll = after("teacher", "today", "الحضور").a("rows"); assertEquals(listOf("سالم"), drawable(roll).map { it.s("title") }); assertTrue(drawable(roll.map { it.deepCopy().apply { addProperty("trailing", "٩٤") } }).isEmpty())
        assertEquals("كريم، ووائل، وأنس، وهاني", namesSaid(listOf("كريم", "وائل", "أنس", "هاني"))); assertEquals("سالم", namesSaid(listOf("سالم")))
        assertEquals("NSH-1001", firstRecite(saved("teacher", "student/NSH-1001").o("screen"))!!.s("studentId")); assertNull(firstRecite(null))
        assertEquals("٢:٤٠", clockSaid(160_000)); assertEquals("٠:٠١", clockSaid(300)); assertEquals("٥:٠٠", clockSaid(300_000)); assertEquals("٠:٠٠", clockSaid(0))
    }
    private val twins by lazy { Twins(json(java.io.File("src/main/assets/twins.json").readText())) }
    private fun verses(span: IntRange) = codesOf(span.first, span.last).map { code -> Verse(code, pageOf(code), book[Games.lineOf(code)].map { w -> w.split('|').let { Token(it[0], it[0], it) } }, "") }
    @Test fun noWrongAnswerEverMisleads() {
        assertEquals(0, Games.lineOf(1001)); assertEquals(6235, Games.lineOf(114006)); assertTrue(twins.alike(2003, 8003)); assertTrue("asked one way only", twins.alike(8003, 2003)); assertFalse(twins.alike(48001, 48002))
        for (span in listOf(48001..48005, 67001..67012, 55001..55030, 108001..108003, 18054..18061)) for (seed in 0..5) {
            val all = verses(span); val quests = Games(all, book, twins, kotlin.random.Random(seed)).five(); val about = "$span/$seed"
            assertEquals(about, 5, quests.size)
            for (q in quests) when (q) {
                is OrderQuest -> { assertEquals(about, (q.first until q.verse.words.size).toList(), q.tiles.sorted()); assertTrue(about, q.tiles.size in 3..6 && q.tiles.map { q.verse.plain[it] } != q.tiles.sorted().map { q.verse.plain[it] }) }
                is FillQuest -> {
                    val right = q.verse.words[q.gap]; val fits = Games.fitting(book, q.verse.words.map { it.forms }, q.gap); val wrong = q.choices.filterIndexed { i, _ -> i != q.right }
                    assertTrue(about, q.gap > 0 && right.plain.length > 2 && q.choices[q.right].token === right && q.choices.size == 3 && right.forms.any { it in fits })
                    assertTrue("$about: ${right.plain} beside ${wrong.map { it.token.plain }}", wrong.none { c -> Games.resembles(c.token, right) || c.token.forms.any { it in fits } } && !Games.resembles(wrong[0].token, wrong[1].token))
                }
                is NextQuest -> { val right = q.choices[q.right]; assertEquals(about, q.verse.code + 1, right.code); assertTrue(about, q.choices.size == 3 && q.choices.filter { it !== right }.none { twins.alike(it.code, right.code) || it.plain.take(3) == right.plain.take(3) || it.plain == right.plain }) }
            }
        }
        // An ayah said again and again has no one ayah after it.
        val rahman = Games(verses(55013..55030), book, twins, kotlin.random.Random(3)); assertNull(rahman.next(verses(55013..55013)[0])); assertTrue(rahman.next(verses(55014..55014)[0]) != null)
        // Of a long ayah only its last five words are taken out, and of a short one as many as two rows hold.
        val games = Games(verses(48001..48005), book, twins, kotlin.random.Random(3)); assertEquals(5, games.order(verses(48004..48004)[0])!!.tiles.size); assertEquals(0, games.order(verses(48001..48001)[0])!!.first); assertNull(games.order(verses(112002..112002)[0]))
        assertTrue(Games.resembles(Token("", "", listOf("السكينه")), Token("", "", listOf("والسكينه")))); assertFalse(Games.resembles(Token("", "", listOf("نصرا")), Token("", "", listOf("عزيزا"))))
    }
    @Test fun anAyahAloneIsStillAskedAbout() {
        // Of a page that holds one ayah the words to choose from are its own.
        val all = verses(2282..2282); val quests = Games(all, book, twins, kotlin.random.Random(2)).five(); assertTrue(quests.map { it.kind }.toString(), quests.size >= 2 && quests.any { it is FillQuest })
    }
    @Test fun aMarkThatWaitsStaysWhereItWasPut() {
        val answer = saved("teacher", "today"); val args = com.google.gson.JsonArray().apply { add("NSH-1016"); add("2026-12-27"); add("absent"); add("الشيخ فارس") }
        fun roll(data: JsonObject) = data.o("screen")!!.a("blocks").first { b -> b.s("type") == "rows" && seatsOf(b.a("rows")) != null }.a("rows")
        val kept = keptMark(answer, args); assertEquals(Place.ABSENT, seatsOf(roll(kept))!!.last().place); assertEquals("the server's own answer was changed", Place.WAITING, seatsOf(roll(answer))!!.last().place)
        // The choice that is on offers to take itself away.
        assertTrue(roll(kept).last().a("segments").first { it.b("selected") }.o("action")!!.getAsJsonArray("args")[2].isJsonNull)
        // Opened again with no network, what waits on the phone to be sent is still there; a mark of another day is not put on this one.
        fun sent(day: String) = listOf(JsonObject().apply { addProperty("name", "setAttendance"); add("args", args.deepCopy().apply { set(1, com.google.gson.JsonPrimitive(day)) }) })
        assertEquals(Place.ABSENT, seatsOf(roll(withWaiting(answer, sent("2026-12-27"))))!!.last().place); assertEquals(Place.WAITING, seatsOf(roll(withWaiting(answer, sent("2026-12-20"))))!!.last().place)
        args.set(2, com.google.gson.JsonNull.INSTANCE); assertEquals(Place.WAITING, seatsOf(roll(keptMark(kept, args)))!!.last().place)
    }
    @Test fun aShortPassageBringsItsNeighbours() {
        val page = verses(112001..114006); assertEquals(listOf(112001, 112002, 112003, 112004), widened(page, 112001..112004).map { it.code }); assertEquals(5, widened(page, 113005..113005).size); assertTrue(widened(page, 113005..113005).any { it.code == 113005 })
        assertEquals(listOf(0, 0, 1, 1, 2), Games.linesOf(listOf(40f, 40f, 40f, 40f, 90f), 8f, 100f)); assertEquals(listOf(0), Games.linesOf(listOf(400f), 8f, 100f))
        assertEquals("أتممتَ خمسة", finishedSaid(5, false)); assertEquals("أتممتِ سؤالين", finishedSaid(2, true)); assertEquals("أعدهما مرّةً", againSaid(2, false)); assertEquals("أعيديها مرّةً", againSaid(3, true)); assertEquals("آيتان تحتاجان مرّةً أخرى", needSaid(2)); assertEquals("٣ آياتٍ تحتاج مرّةً أخرى", needSaid(3))
    }

    /* ——— 1.6.0: the low sky of every inner screen (LowRules.kt) ——— */
    private fun lowAt(role: String, key: String): Low {
        val answer = saved(role, key); val screen = answer.o("screen")!!; val id = key.substringBefore('|')
        return lowOf(id, screen.s("title") ?: "", drawn(id, screen, emptySet()), answer.o("shell"), screen.s("native") != null)
    }
    /** Every saved answer of every role, through the rules: the table is printed to be read by a human eye, and compared with the one read before. */
    @Test fun theSkyOfEveryScreen() {
        val lines = javaClass.classLoader!!.getResource("low.txt")!!.readText().trim().lines(); val wrong = mutableListOf<String>()
        lines.forEach { line ->
            val (place, before) = line.split(" => ", limit = 2); val role = place.substringBefore(' '); val key = place.substringAfter(' ')
            val now = if (before == "home") "home" else lowAt(role, key).told()
            println("$place => $now")
            if (now != before) wrong += "$place\n  was  $before\n  now  $now"
        }
        assertEquals("", wrong.joinToString("\n"))
        // No answer is left out of the table.
        listOf("student", "student-girl", "parent", "teacher", "supervisor", "admin").forEach { role -> json(text(role, "index.json")).keySet().forEach { key -> assertTrue("$role $key", lines.any { it.startsWith("$role $key => ") }) } }
    }
    private fun low(id: String, blocks: String, girl: Boolean = false, title: String = "الاسم") = lowOf(id, title, com.google.gson.JsonParser.parseString(blocks).asJsonArray.map { it.asJsonObject }, json("""{"girl":$girl}"""))
    private fun garden(juz: Int, part: Double, girl: Boolean = false) = low("garden", """[{"type":"garden","juz":$juz,"part":$part,"girl":$girl}]""")
    @Test fun theGardenIsCountedInWords() {
        assertEquals("بذرتك الأولى تنمو", garden(0, 0.3).say); assertEquals("٣٠٪ من الجزء الأوّل", garden(0, 0.3).line); assertNull(garden(0, 0.0).line)
        assertEquals("جزءٌ واحدٌ حفظتِه", garden(1, 0.0, true).say); assertNull(garden(1, 0.0).line); assertEquals("جزءان حفظتَهما", garden(2, 0.5).say); assertEquals("والثالث ينمو: ٥٠٪ منه", garden(2, 0.5).line)
        assertEquals("عشرة أجزاءٍ حفظتَها", garden(10, 0.5).say); assertEquals("والحادي عشر ينمو: ٥٠٪ منه", garden(10, 0.5).line); assertEquals("٢١ جزءاً حفظتَها", garden(21, 0.1).say); assertEquals("والثاني والعشرون ينمو: ١٠٪ منه", garden(21, 0.1).line)
        assertEquals("ثلاثون جزءاً", garden(30, 0.0, true).say); assertEquals("بارك الله لكِ فيها", garden(30, 0.0, true).line)
        val chest = low("garden", """[{"type":"garden","juz":3,"part":0.2,"girl":true},{"type":"chest","title":"صندوق","action":{"type":"command"}}]"""); assertEquals("افتحي الصندوق", chest.seam?.label); assertEquals(1, chest.page.size)
    }
    @Test fun twoChildrenMakeASwitch() {
        val kids = """{"type":"kids","items":[{"id":"a","name":"بشر","selected":false,"action":{"type":"param","key":"student","value":"a"}},{"id":"b","name":"لينا","girl":true,"selected":true,"action":{"type":"param","key":"student","value":"b"}}]}"""
        val book = low("notebook", """[$kids,{"type":"note","title":"دفتر هذا الأسبوع","text":"توقيعكم يخبر المعلّمة أنكم اطّلعتم.","icon":"edit","action":{"label":"وقّعت","action":{"type":"command"}}},{"type":"empty","title":"الدفتر فارغ"}]""")
        assertNull(book.say); assertEquals("دفتر هذا الأسبوع: توقيعكم يخبر المعلّمة أنكم اطّلعتم.", book.line); assertEquals("وقّعت", book.seam?.label); assertEquals(listOf("بشر", "لينا"), book.switch.map { it.label }); assertEquals("b", book.switch.single { it.on }.id); assertEquals(listOf("empty"), book.page.map { it.s("type") })
        val signed = low("notebook", """[{"type":"note","title":"وُقّع دفتر هذا الأسبوع","text":"جزاكم الله خيراً على المتابعة."},{"type":"rows","rows":[{"id":"2026-12-27","title":"الأحد"}]}]"""); assertEquals("وُقّع دفتر هذا الأسبوع", signed.say); assertNull(signed.seam); assertEquals(Form.SAID, signed.form)
        val file = low("file", """[$kids,{"type":"stats","items":[{"label":"الأجزاء","value":"٠","of":"٣٠"},{"label":"السلسلة","value":"١١"}]},{"type":"meter","label":"نحو الجزء ١","value":12,"max":100}]""")
        assertEquals("الجزء الأوّل ينمو، ١٢٪ منه", file.line); assertEquals(0, (file.life as Life.Trees).whole); assertEquals(1, file.page.size)
        assertEquals("لا جزء بعد", low("file", """[{"type":"stats","items":[{"label":"الأجزاء","value":"٠","of":"٣٠"}]},{"type":"meter","label":"نحو الجزء ١","value":0,"max":100}]""").say)
    }
    private fun people(n: Int, girl: Boolean) = (1..n).joinToString(",") { """{"id":"risk-$it","title":"سمر","avatar":{"letter":"س","girl":$girl},"tone":"warn"}""" }
    @Test fun whoNeedsAttentionIsCountedAsArabicCounts() {
        fun said(n: Int, girl: Boolean) = low("halaqa", """[{"type":"filter","key":"halaqa","value":"a","options":[{"value":"a","label":"حلقة عاصم"},{"value":"b","label":"حلقة نافع"}]},{"type":"section","title":"يحتاجون انتباهك"},{"type":"rows","rows":[${people(n, girl)}]},{"type":"section","title":"حلقة عاصم","sub":"الشيخ"},{"type":"rows","rows":[{"id":"x","title":"بشر التجريبي","avatar":{"letter":"ب","girl":$girl}}]}]""").line
        assertEquals("سمر تحتاج انتباهك", said(1, true)); assertEquals("اثنتان تحتاجان انتباهك", said(2, true)); assertEquals("ثلاثٌ يحتجن انتباهك", said(3, true)); assertEquals("اثنان يحتاجان انتباهك", said(2, false)); assertEquals("أربعةٌ يحتاجون انتباهك", said(4, false))
        // Five is where the server stops: there may be more.
        assertEquals("في الحلقة من يحتاج انتباهك", said(5, false))
        val only = low("halaqa", """[{"type":"section","title":"يحتاجون انتباهك"},{"type":"rows","rows":[${people(1, false)}]},{"type":"section","title":"حلقة عاصم","sub":"الشيخ · طالبٌ واحد"},{"type":"rows","rows":[{"id":"1","title":"بشر التجريبي","avatar":{"letter":"ب","girl":false}}]}]""")
        assertEquals("حلقة عاصم", only.say); assertEquals("سمر يحتاج انتباهك", only.line); assertEquals("طلاب الحلقة", only.page[2].s("title")); assertEquals("الشيخ · طالبٌ واحد", only.page[2].s("sub")); assertTrue((only.life as Life.Mates).list.single().needs)
    }
    @Test fun aNumberIsNeverMoreThanTheAnswerHolds() {
        fun words(n: Int) = low("words", """[{"type":"rows","rows":[${(1..n).joinToString(",") { """{"id":"$it","title":"وَهُوَ","icon":"mic"}""" }}]}]""")
        assertEquals("١٢ كلمةً", words(12).say); assertNull(words(40).say); assertEquals(Form.QUIET, words(40).form); assertEquals("كلمتان", words(2).say)
        // A list whose noun is not known says nothing.
        assertEquals(Form.QUIET, low("family-rewards", """[{"type":"rows","rows":[{"id":"1","title":"نزهة","icon":"gift","trailing":"١٠٠"}]}]""").form)
        fun plans(n: Int) = low("plan", """[{"type":"section","title":"ينتظر اعتمادك","sub":"أعدّها المساعد"},{"type":"rows","rows":[${(1..n).joinToString(",") { """{"id":"$it","title":"سالم","segments":[{"label":"اعتمد","selected":false,"action":{"type":"command","name":"approvePlans","args":[]}}]}""" }}]}]""")
        assertEquals("مقرّرٌ واحدٌ ينتظر اعتمادك", plans(1).say); assertEquals("أعدّه المساعد", plans(1).line); assertEquals("مقرّران ينتظران اعتمادك", plans(2).say); assertEquals("١٢ مقرّراً تنتظر اعتمادك", plans(12).say)
        // What is alike in every row and takes away is never offered for all of them.
        assertNull(low("slots", """[{"type":"rows","rows":[{"id":"1","title":"الثلاثاء","icon":"calendar","segments":[{"label":"أغلقه","action":{"type":"command"}}]},{"id":"2","title":"الأربعاء","icon":"calendar","segments":[{"label":"أغلقه","action":{"type":"command"}}]}]}]""").seam)
    }
    @Test fun medalsMarketAndRequestsAtTheirEdges() {
        fun medals(has: Int, waits: Int, girl: Boolean = false) = low("medals", """[{"type":"rows","rows":[${((1..has).map { "green" } + (1..waits).map { "muted" }).joinToString(",") { """{"id":"m","title":"الإتقان","icon":"medal","tone":"$it"}""" }}]}]""", girl)
        assertEquals("أوّل وسامٍ ينتظركِ", medals(0, 9, true).say); assertNull(medals(0, 9).line); assertEquals("وسامٌ واحدٌ نلتَه", medals(1, 1).say); assertEquals("وواحدٌ في الطريق", medals(1, 1).line); assertEquals("وسامان نلتِهما", medals(2, 2, true).say); assertEquals("واثنان في الطريق", medals(2, 2).line); assertEquals("ثلاثة عشر وساماً نلتَها", medals(13, 0).say); assertNull(medals(13, 0).line); assertEquals("و١١ في الطريق", medals(3, 11).line)
        fun market(wallet: String, vararg prices: String) = low("market", """[{"type":"stats","items":[{"label":"ثمارك","value":"$wallet"}]},{"type":"filter","key":"corner","value":"decor","options":[{"value":"program","label":"البرنامج"},{"value":"decor","label":"الزينة"}]},{"type":"rows","rows":[${prices.joinToString(",") { """{"id":"$it","title":"فانوس","icon":"sprout","tone":"green","trailing":"$it"}""" }},{"id":"own","title":"مقعد","icon":"sprout","tone":"muted","trailing":"١٠"}]}]""")
        assertEquals("ينقصك ٥٤ ثمرةً لأقربها", market("٦", "٦٠", "٧٠").line); assertEquals("ثمارك تكفي أيّاً منها", market("٩٩", "٦٠", "٧٠").line); assertEquals("ثمارك تكفي واحدةً من اثنتين", market("٦٥", "٦٠", "٧٠").line); assertEquals("ينقصك ٣ ثمراتٍ لأقربها", market("٥٧", "٧٠", "٦٠").line); assertEquals(listOf(60, 70), (market("٥٧", "٧٠", "٦٠").life as Life.Prices).list); assertEquals("لا ثمار بعد", market("٠", "٦٠", "٧٠").pill?.label)
        fun requests(n: Int) = low("applications", """[{"type":"filter","key":"stage","value":"all","options":[{"value":"all","label":"الكل","badge":$n},{"value":"received","label":"مُستلَم","badge":$n},{"value":"screening","label":"تدقيق","badge":0},{"value":"closed","label":"مغلقة"}]},{"type":"empty","icon":"inbox","title":"لا طلبات هنا"}]""")
        assertEquals("لا طلبات في الطريق", requests(0).say); assertEquals("طلبٌ واحدٌ في الطريق", requests(1).say); assertEquals("ثلاثة طلباتٍ في الطريق", requests(3).say); assertEquals("لا طلبات هنا", requests(3).line); assertEquals(2, (requests(3).life as Life.Stations).list.size)
        val none = low("interviews", """[{"type":"rows","rows":[{"id":"slots","title":"مواعيد الأهل"}]},{"type":"section","title":"بانتظار موعد","action":{"label":"رتّبها تلقائياً","action":{"type":"command"}}},{"type":"rows","rows":[{"id":"1","title":"هاني"},{"id":"2","title":"رامي"},{"id":"3","title":"سالم"}]}]"""); assertEquals("ثلاثة طلباتٍ تنتظر موعداً", none.say); assertEquals("رتّبها تلقائياً", none.seam?.label); assertNull(none.page[0].o("action")); assertEquals("slots", none.page.last().a("rows")[0].s("id"))
        assertEquals("لا أحد ينتظر موعداً", low("interviews", """[{"type":"section","title":"مقابلاتي"},{"type":"rows","rows":[{"id":"1","title":"هاني"}]}]""").line); assertEquals("لا مقابلات الآن", low("interviews", """[{"type":"rows","rows":[{"id":"slots","title":"مواعيد الأهل"}]},{"type":"empty","icon":"interview","title":"لا مقابلات الآن"}]""").say)
    }
    @Test fun figuresUnderANameAreSaidInWords() {
        assertEquals("٤ أجزاء · ٧ لقاءاتٍ متتالية", standingSaid("٤ جزء · السلسلة ٧")); assertEquals("جزءٌ واحد · ١٧ لقاءً متتالياً", standingSaid("١ جزء · السلسلة ١٧")); assertEquals("لا جزء بعد", standingSaid("٠ جزء · السلسلة ٠")); assertEquals("جزءان · لقاءان متتاليان", standingSaid("٢ جزء · السلسلة ٢")); assertEquals("260001 · حلقة عاصم", standingSaid("260001 · حلقة عاصم"))
    }
    @Test fun aChoiceIsTheChosenOneAtOnce() {
        val filter = json("""{"type":"filter","key":"view","value":"plan","options":[{"value":"plan"},{"value":"lessons"}]}"""); val kids = json("""{"type":"kids","items":[{"id":"a","selected":true},{"id":"b","selected":false}]}""")
        assertEquals("lessons", chosenBy(listOf(filter), mapOf("view" to "lessons"))[0].s("value")); assertEquals("plan", filter.s("value")); assertEquals("plan", chosenBy(listOf(filter), mapOf("view" to "other"))[0].s("value")); assertEquals("plan", chosenBy(listOf(filter), emptyMap())[0].s("value"))
        assertEquals("b", chosenBy(listOf(kids), mapOf("student" to "b"))[0].a("items").single { it.b("selected") }.s("id")); assertEquals("a", chosenBy(listOf(kids), mapOf("student" to "c"))[0].a("items").single { it.b("selected") }.s("id"))
    }
    @Test fun theGardenKeepsItsTreesInSight() {
        for (n in 0..30) { val rows = gardenRows(n); assertEquals(n, rows.sum()); assertTrue("$n: $rows", rows.last() <= 4 && rows.none { it < 0 } && (n < 4 || rows.none { it == 0 })) }
        for ((w, h) in listOf(393f to 553f, 360f to 416f, 320f to 416f, 820f to 767f)) for (n in 1..30) {
            val all = gardenPlaces(n, w, h); assertEquals(n, all.size); assertEquals((0 until n).toList(), all.map { it.i })
            all.forEach { s -> assertTrue("$n in $w: ${s.i} at ${s.x} of ${s.high}", s.x - s.high * 0.42f > -3f && s.x + s.high * 0.42f < w + 3f && s.y < h * 0.93f && s.y - s.high * 1.04f > h * 0.28f) }
            // The front row keeps a little off the left edge, and no tree hides more than a third of the one beside it.
            all.filter { it.row == all.last().row }.forEach { assertTrue(it.x > w * 0.15f) }
            all.groupBy { it.row }.values.forEach { row -> row.zipWithNext { a, b -> assertTrue("$n in $w: too near", a.x - b.x > (a.high + b.high) * 0.36f * 0.6f) } }
        }
        assertEquals("الجزء ٢٧ · نخلة", treeTag(3, 4, 0.47f)); assertEquals("الجزء ٢٦ · ٤٧٪", treeTag(4, 4, 0.47f))
        assertEquals("أربع أشجار، لكلّ جزءٍ شجرة", treesSaid(4, 0f)); assertEquals("شجرةٌ واحدة، لكلّ جزءٍ شجرة، وشجرةٌ تنمو، ١٢٪ من جزئها", treesSaid(1, 0.12f)); assertEquals("شجرةٌ تنمو، ٣٠٪ من جزئها", treesSaid(0, 0.3f)); assertEquals("", treesSaid(0, 0f)); assertEquals(1f, treeSize(1f)); assertEquals(0.34f, treeSize(0f))
        assertEquals(listOf("بلغتَ" to false, "﴿وَرَتِّلِ الْقُرْآنَ﴾" to true, "فامضِ" to false), versesIn("بلغتَ ﴿وَرَتِّلِ الْقُرْآنَ﴾ فامضِ")); assertEquals(listOf("أوّل الطريق" to false), versesIn("أوّل الطريق"))
    }
    @Test fun whatAPageReadsInItsRows() {
        assertEquals(27 to 12, dayIn("٢٧ كانون الأول")); assertEquals(4 to 1, dayIn("٤ كانون الثاني")); assertNull(dayIn("٤/١٠")); assertNull(dayIn("اليوم")); assertNull(dayIn("قبل ٢٢ يوماً")); assertNull(dayIn(null))
        assertEquals("كانون ١", monthShort(12)); assertEquals("كانون ٢", monthShort(1)); assertEquals("تشرين ١", monthShort(10)); assertEquals("نيسان", monthShort(4))
        fun week(day: Int) = weekOf(java.time.LocalDate.of(2026, 12, day), sunday)
        assertEquals("هذا الأسبوع", week(27)); assertEquals("الأسبوع الماضي", week(23)); assertEquals("الأسبوع الماضي", week(20)); assertEquals("قبله", week(19)); assertEquals("هذا الأسبوع", weekOf(java.time.LocalDate.of(2026, 12, 27), java.time.LocalDate.of(2026, 12, 31)))
        assertEquals(listOf("أ", "ب"), partsOf("أ، ب")); assertEquals(listOf("أ", "ب", "و٢ غيرها"), partsOf("أ، ب، ج، د"))
        assertTrue(tells(json("""{"title":"العمر","trailing":"١١ سنة","icon":"child"}"""))); assertFalse(tells(json("""{"title":"حلقة عاصم","trailing":"٤/١٠","icon":"halaqa"}"""))); assertFalse(tells(json("""{"title":"سالم","trailing":"0700000010","action":{"type":"link","url":"tel:0700000010"}}"""))); assertFalse(tells(json("""{"title":"وَهُوَ","trailing":"٢٣ كانون الأول","icon":"mic"}""")))
        assertEquals("س", letterOf("أ. سالم التجريبي")); assertEquals("ف", letterOf("الشيخ فارس")); assertEquals("ه", letterOf("هاني سالم")); assertEquals("", letterOf("")); assertEquals("ر", letterOf("أ.رنا")); assertEquals("س", letterOf("الأستاذ الدكتور سالم")); assertEquals("أ", letterOf("أنس")); assertEquals("أ", letterOf("أ."))
        assertEquals("بشر", calledName("بشر التجريبي")); assertEquals("عبد الرحمن", calledName("عبد الرحمن التجريبي")); assertEquals("سيف الدين", calledName("سيف الدين هاني")); assertEquals("", calledName(""))
        assertEquals("لقاءاتٌ متتالية", labelSaid("السلسلة", 7)); assertEquals("المتوسّط", labelSaid("المتوسط", 85)); assertEquals("الحضور", labelSaid("الحضور", null))
        // A zero is a mark: it stands on the foot of the chart, and nothing else does.
        assertEquals(0f, markAt(0f, 79f), 0f); assertEquals(1f, markAt(100f, 79f), 0.001f); assertTrue(markAt(84f, 79f) > 0.18f)
        assertEquals("drop", signOf("أوّل الغيث")); assertEquals("seat", signOf("البكور")); assertEquals("ribbon", signOf("وسامٌ لم يُعرف")); assertEquals("سُمّع بلا علامة", heardWith(0)); assertEquals("سُمّع بعلامتين", heardWith(2)); assertEquals("سُمّع بـ٣ علامات", heardWith(3)); assertEquals("سُمّع بـ١٢ علامة", heardWith(12))
        assertEquals(36f, hillAt(0f, 390f, 36f), 0.1f); assertEquals(0f, hillAt(195f, 390f, 36f), 0.1f); assertTrue(hillAt(60f, 390f, 36f) in 12f..26f && Math.abs(hillAt(60f, 390f, 36f) - hillAt(330f, 390f, 36f)) < 0.1f)
        assertTrue(refuses(json("""{"label":"ألغِ النشاط","style":"soft"}""")) && refuses(json("""{"label":"أخرِجه"}""")) && !refuses(json("""{"label":"تسجيل الخروج","style":"soft"}""")))
    }

    /* ——— 1.6.0, after the review ——— */
    /** Everything bought is in the garden itself; the crescent and the stars are there by night, and by day it is said. */
    @Test fun nothingPaidForIsLost() {
        val all = setOf("flowers", "lantern", "bench", "birds", "palm", "fountain", "stream", "arch", "well", "kite", "sign", "moon", "stars")
        assertEquals("هلالٌ في السماء، وسماءٌ مرصّعة، تراهما في بستانك ليلاً", byNight(all, girl = false, night = false)); assertEquals("هلالٌ في السماء، ترينه في بستانكِ ليلاً", byNight(setOf("moon", "kite"), girl = true, night = false)); assertEquals("سماءٌ مرصّعة، تراها في بستانك ليلاً", byNight(setOf("stars"), girl = false, night = false))
        assertNull(byNight(all, girl = false, night = true)); assertNull(byNight(all - "moon" - "stars", girl = true, night = false))
        for (night in listOf(false, true)) { val there = meadow.laid(4, 0.47f, all, night, 390f, 548f).filter { it.tree < 0 }.map { it.picture.name }; assertEquals(listOf("arch", "bench", "birds", "fountain", "kite", if (night) "lantern-lit" else "lantern", "palm-pot", "roses", "roses", "seed", "seed", "seed", "sign", "well"), there.sorted()) }
        assertTrue(meadow.laid(4, 0.47f, emptySet(), false, 390f, 548f).none { it.tree < 0 && it.picture.name != "seed" })
        // And it is heard, for who does not see it: each thing once, the crescent and the stars by night.
        assertNull(boughtSaid(emptySet(), girl = false, night = true)); assertEquals("وفي بستانك: مقعدٌ للمراجعة، وبئرٌ عذبة", boughtSaid(setOf("well", "bench", "moon"), girl = false, night = false)); assertEquals("وفي بستانكِ: هلالٌ في السماء، ولوحةٌ باسمكِ", boughtSaid(setOf("sign", "moon"), girl = true, night = true))
        assertEquals(all.size, boughtSaid(all, girl = false, night = true)!!.split("، و").size)
    }
    /* ——— The real garden: its pictures and their places ——— */
    private val folder = java.io.File("src/main/assets/garden")
    private val meadow by lazy { GardenBook(json(java.io.File(folder, "garden.json").readText())) }
    @Test fun everyPictureOfTheGardenIsThere() {
        assertTrue(meadow.pictures.size > 40); meadow.pictures.values.forEach { p -> val file = java.io.File("src/main/assets", p.file); assertTrue("${p.name} has no file", file.length() > 1000); assertTrue(p.name, p.wide > 0f && p.high > 0f) }
        assertEquals(meadow.pictures.keys.toList().sorted(), folder.list()!!.filter { it.endsWith(".webp") }.map { it.removeSuffix(".webp") }.sorted())
        // Every kind at every age, and both of its whole trees.
        for (kind in 0..4) { for (part in listOf(0.01f, 0.14f, 0.15f, 0.44f, 0.45f, 0.74f, 0.75f, 0.99f)) assertTrue("$kind at $part", meadow.pictures[meadow.nameOf(kind, kind, part)]?.foot != null); for (i in listOf(kind, kind + 5)) assertTrue("$i", meadow.pictures[meadow.nameOf(i, 30, 0f)]?.foot != null) }
        assertEquals("olive-5a", meadow.nameOf(0, 30, 0f)); assertEquals("olive-5b", meadow.nameOf(5, 30, 0f)); assertEquals("vine-5a", meadow.nameOf(14, 30, 0f)); assertEquals("fig-2", meadow.nameOf(1, 1, 0.3f)); assertEquals("palm-4", meadow.nameOf(3, 3, 0.9f))
        for (name in listOf("ground-day", "ground-night", "moon", "stars", "stream", "lantern-lit", "seed")) assertTrue(name, name in meadow.pictures); assertEquals(4, meadow.pictures.getValue("sign").board.size)
        meadow.things.values.filter { it.high > 0f }.forEach { assertTrue(it.name, it.xs.isNotEmpty() && meadow.pictures[it.name]?.foot != null) }
    }
    /** Every tree and every thing stands where the artist's own reckoning puts it (tools/compose.py wrote garden.txt), with the same air before it. */
    @Test fun theGardenIsLaidAsItsArtistLaidIt() {
        val scenes = javaClass.classLoader!!.getResource("garden.txt")!!.readText().trim().split("# ").filter { it.isNotBlank() }; assertEquals(5, scenes.size)
        for (scene in scenes) {
            val lines = scene.trim().lines(); val head = lines[0].split(' '); val decor = head[2].split(',').map { when (it) { "roses" -> "flowers"; "palm-pot" -> "palm"; else -> it } }.toSet()
            val laid = meadow.laid(head[0].toInt(), head[1].toFloat(), decor, head[3] == "night", head[4].toFloat(), head[5].toFloat()); assertEquals(lines[0], lines.size - 1, laid.size)
            lines.drop(1).zip(laid).forEach { (line, l) -> val told = line.split(' '); assertEquals(told[0], l.picture.name); assertEquals(line, told[1].toFloat(), l.x, 0.05f); assertEquals(line, told[2].toFloat(), l.y, 0.05f); assertEquals(line, told[3].toFloat(), l.scale, 0.0002f); assertEquals(line, told[4].toFloat(), l.veil, 0.0005f) }
        }
    }
    @Test fun theGardensColoursAndItsSky() {
        assertNull(meadow.tone(0f, false)); val day = meadow.tone(0.15f, false)!!; assertEquals(0.85f, day[0], 0.001f); assertEquals(0f, day[1], 0.001f); assertEquals(0.15f * 0.7f * 255f, day[4], 0.05f); assertEquals(1f, day[18], 0f)
        // By night a grey keeps its share of the night's own blue, and nothing grows lighter.
        val night = meadow.tone(0f, true)!!; assertEquals(0.33f, night[0] + night[1] + night[2], 0.001f); assertEquals(0.5f, night[5] + night[6] + night[7], 0.001f); assertEquals(0.83f, night[10] + night[11] + night[12], 0.001f); assertEquals(0f, night[4], 0f)
        assertEquals(0.15f, airAt(0.40f), 0.0001f); assertEquals(0f, airAt(0.80f), 0f)
        // The horizon is at the same share of the picture on every screen, and white words end over the deep of the sky wherever they are not large.
        for ((w, h) in listOf(390f to 548f, 360f to 382f, 768f to 634f, 1024f to 441f)) assertEquals(0.335f, groundShare(h * 0.335f, w, h), 0.001f)
        for ((screen, words) in listOf((393f to 851f) to 121f, (393f to 851f) to 144f, (360f to 640f) to 121f, (768f to 1024f) to 121f)) { val (high, down) = gardenRoom(words, screen.second * 0.65f, screen.first) { it * 0.29f }; val share = groundShare(words - down, screen.first, high); assertTrue("$screen: $share, $high, $down", share <= 0.2f && high + down <= screen.second * 0.71f) }
        assertEquals(0f, skyShade(0.1f), 0f); assertTrue(skyShade(0.195f) in 0.5f..0.56f && skyShade(0.5f) in 0.7f..0.75f && skyShade(0.18f) < skyShade(0.21f))
    }
    @Test fun whatIsApprovedIsSaid() {
        fun command(days: String) = """{"type":"command","name":"approvePlans","args":["s",[$days],"by"]}"""
        assertEquals(2, sittingsIn(json(command("\"a\",\"b\"")))); assertEquals(1, sittingsIn(json(command("\"a\"")))); assertEquals(1, sittingsIn(json("""{"name":"advance","args":["s",["a","b"]]}"""))); assertEquals(1, sittingsIn(null))
        fun plan(days: String) = low("plan", """[{"type":"section","title":"ينتظر اعتمادك","sub":"أعدّها المساعد"},{"type":"rows","rows":[{"id":"1","title":"سالم","segments":[{"label":"اعتمد","selected":false,"action":${command(days)}}]}]}]""").page[0].s("sub")
        assertEquals("المكتوب مقرّر أوّل لقاء، والاعتماد له ولما بعده", plan("\"a\",\"b\"")); assertNull(plan("\"a\""))
    }
    /** The same deed is kept once; another one on the same student since makes it a new one. */
    @Test fun whatWaitsIsNotKeptTwice() {
        fun mark(value: String) = json("""{"name":"setAttendance","args":["s1","2026-12-27",$value,"by"]}""")
        val here = mark("\"present\"").getAsJsonArray("args")
        assertTrue(alreadyWaits("setAttendance", here, listOf(mark("\"present\"")))); assertFalse(alreadyWaits("setAttendance", here, listOf(mark("\"present\""), mark("null")))); assertFalse(alreadyWaits("rate", here, listOf(mark("\"present\"")))); assertFalse(alreadyWaits("setAttendance", here, emptyList())); assertFalse(alreadyWaits("signOut", null, emptyList()))
        assertTrue(whole(json("""{"name":"setEconomy","args":[{"enabled":true}]}"""))); assertTrue(whole(json("""{"name":"setChallenges","args":[[1]]}"""))); assertFalse(whole(json("""{"name":"setAttendance","args":["s"]}"""))); assertFalse(whole(json("""{"name":"recite","args":[{}]}"""))); assertFalse(whole(null))
    }
    @Test fun whatWasSaidAndWaitsIsSeenInItsLine() {
        fun said(who: String, from: String, text: String) = json("""{"name":"sendMessage","args":[{"studentId":"$who","from":"$from","text":"$text"}]}""")
        val send = said("s1", "parent", "\$text")
        assertEquals(listOf("أ", "ب"), Unsent.waiting(listOf(said("s1", "parent", "أ"), said("s2", "parent", "ج"), said("s1", "staff", "د"), json("""{"name":"readMessages","args":[["m"]]}"""), said("s1", "parent", "ب")), send)); assertTrue(Unsent.waiting(listOf(said("s1", "parent", "أ")), null).isEmpty())
    }
    /** Marks made and not saved come back with their note, for half a day, and only on the same portion of the same student. */
    @Test fun marksNotSavedAreKept() {
        val kept = Drafts.write(listOf(json("""{"key":"59:23:1","kind":"error","text":"هُوَ"}""")), "قراءة طيّبة", 1_000_000L)
        val back = Drafts.read(kept, 1_000_000L + 3600_000L)!!; assertEquals("59:23:1", back.a("marks").single().s("key")); assertEquals("قراءة طيّبة", back.s("note"))
        assertNull(Drafts.read(kept, 1_000_000L + 13 * 3600_000L)); assertNull(Drafts.read(null, 0L)); assertNull(Drafts.read("[", 0L))
        fun target(who: String, to: Int) = json("""{"studentId":"$who","portionType":"hifz","span":{"kind":"quran","from":59023,"to":$to}}""")
        assertEquals(Drafts.placeOf(target("a", 59024)), Drafts.placeOf(target("a", 59024))); assertTrue(Drafts.placeOf(target("a", 59024)) != Drafts.placeOf(target("b", 59024)) && Drafts.placeOf(target("a", 59024)) != Drafts.placeOf(target("a", 59022)))
        // The words of a page that could not be brought are counted in the phone's own book.
        val book = List(7) { i -> List(i + 1) { "كلمة" } }; assertEquals(2 + 3 + 4, wordsBetween(book, 1002, 1004)); assertEquals(1, wordsBetween(book, 1001, 1001)); assertEquals(0, wordsBetween(book, 114001, 114006))
    }
    @Test fun whatTheRulesHadLetFall() {
        val day = low("day", """[{"type":"verdict","eyebrow":"الأربعاء","title":"جيد جداً · علامتان","stars":4,"lines":[]}]"""); assertEquals("جيد جداً", day.say); assertEquals("علامتان", day.line); assertEquals(4, (day.life as Life.Beads).on); assertEquals(5, (day.life as Life.Beads).of)
        // A dash is no figure.
        assertNull(low("section", """[{"type":"stats","items":[{"label":"المتوسط","value":"—"}]}]""").say); assertTrue(low("section", """[{"type":"stats","items":[{"label":"المتوسط","value":"—"}]}]""").page.isEmpty())
        // Figures beside the stations stay on the page.
        val busy = low("applications", """[{"type":"filter","key":"stage","value":"all","options":[{"value":"all","label":"الكل","badge":3},{"value":"a","label":"أ","badge":1},{"value":"b","label":"ب","badge":2}]},{"type":"stats","items":[{"label":"مقبولون","value":"٧"}]}]"""); assertEquals(listOf("stats"), busy.page.map { it.s("type") })
        assertEquals("لا شيء هنا بعد", low("file", "[]").say)
    }
}
