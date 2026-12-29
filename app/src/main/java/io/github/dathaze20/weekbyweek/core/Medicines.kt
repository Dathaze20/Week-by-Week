package io.github.dathaze20.weekbyweek.core

enum class Form(val label: String) { PEN("Pen"), VIAL("Vial and syringe"), SYRINGE("Prefilled syringe"), TABLET("Tablet") }

/** Numbers behind the estimated level. [source] is where they were read. */
data class LevelModel(val bioavailability: Double, val halfLifeDays: Double, val kaPerDay: Double, val source: String)

/** One step of the label's usual schedule: this dose for at least this many days. */
data class LabelStep(val mg: Double, val days: Int)

/** What the label says to do about a missed dose. */
sealed interface MissedRule {
    /** Take it if no more than [days] days have passed, otherwise skip. */
    data class WithinDays(val days: Int) : MissedRule
    /** Take it if the next dose is at least [days] days away ([moreThan]: more than that), otherwise skip. */
    data class DaysBeforeNext(val days: Int, val moreThan: Boolean = false) : MissedRule
    /** Skip it and take the next one as usual. */
    data object SkipToNext : MissedRule
    /** Take it as soon as possible, never two at once. */
    data object SoonAsPossible : MissedRule
    /** The app has no label for this medicine. */
    data object AskLabel : MissedRule
}

/** Average weight change in a named trial, read from the label. */
data class TrialResult(val name: String, val weeks: Int, val placeboPct: Double, val medicinePct: Double, val dose: String)

/**
 * A medicine the app knows. Every number here was read from the medicine's own U.S. label on
 * DailyMed (or the study named in [LevelModel.source]) in December 2026. The app only pre-fills
 * from this; the person confirms it against their prescription.
 */
data class KnownMedicine(
    val key: String,
    val brand: String,
    val generic: String,
    val forms: List<Form>,
    val everyDays: Int,
    val doses: List<Double>,
    val steps: List<LabelStep>,
    val maxMg: Double?,
    val missed: MissedRule,
    /** Least time between two doses, for changing the day and for catching a double entry. */
    val minGapHours: Int,
    /** Days a multi-dose pen lasts after first use. Null when the label does not give one for it. */
    val discardDays: Int?,
    val level: LevelModel? = null,
    val trials: List<TrialResult> = emptyList(),
    val labelRevised: String = "",
    val setId: String? = null,
) {
    val labelUrl: String? get() = setId?.let { "https://dailymed.nlm.nih.gov/dailymed/drugInfo.cfm?setid=$it" }
}

object Medicines {
    private val semaglutide = LevelModel(0.89, 7.0, 0.0286 * 24, "Ozempic label (12/2026) and Carlsson Petri 2018, PMC6064581")
    private val tirzepatide = LevelModel(0.80, 5.0, 0.0373 * 24, "Mounjaro label (12/2026) and Schneck 2024, PMC10962491")

    val all: List<KnownMedicine> = listOf(
        KnownMedicine(
            key = "ozempic", brand = "Ozempic", generic = "Semaglutide", forms = listOf(Form.PEN, Form.SYRINGE), everyDays = 7,
            doses = listOf(0.25, 0.5, 1.0, 2.0), steps = listOf(LabelStep(0.25, 28), LabelStep(0.5, 28)), maxMg = 2.0,
            missed = MissedRule.WithinDays(5), minGapHours = 48, discardDays = 56, level = semaglutide,
            trials = listOf(TrialResult("30-week monotherapy trial, adults with type 2 diabetes", 30, 1.2 / 89.1 * 100, 4.7 / 96.9 * 100, "1 mg")),
            labelRevised = "12/2026", setId = "adec4fd2-6858-4c99-91d4-531f5f2a2d79",
        ),
        KnownMedicine(
            key = "wegovy", brand = "Wegovy", generic = "Semaglutide", forms = listOf(Form.PEN, Form.SYRINGE), everyDays = 7,
            doses = listOf(0.25, 0.5, 1.0, 1.7, 2.4, 7.2),
            steps = listOf(LabelStep(0.25, 28), LabelStep(0.5, 28), LabelStep(1.0, 28), LabelStep(1.7, 28), LabelStep(2.4, 28)), maxMg = 7.2,
            missed = MissedRule.DaysBeforeNext(2, moreThan = true), minGapHours = 48, discardDays = null, level = semaglutide,
            trials = listOf(TrialResult("68-week trial, adults with obesity or overweight", 68, 2.4, 14.9, "2.4 mg")),
            labelRevised = "12/2026", setId = "ee06186f-2aa3-4990-a760-757579d8f77b",
        ),
        KnownMedicine(
            key = "mounjaro", brand = "Mounjaro", generic = "Tirzepatide", forms = listOf(Form.PEN, Form.VIAL), everyDays = 7,
            doses = listOf(2.5, 5.0, 7.5, 10.0, 12.5, 15.0), steps = listOf(LabelStep(2.5, 28), LabelStep(5.0, 28)), maxMg = 15.0,
            missed = MissedRule.WithinDays(4), minGapHours = 72, discardDays = 30, level = tirzepatide,
            labelRevised = "12/2026", setId = "d2d7da5d-ad07-4228-955f-cf7e355c8cc0",
        ),
        KnownMedicine(
            key = "zepbound", brand = "Zepbound", generic = "Tirzepatide", forms = listOf(Form.PEN, Form.VIAL), everyDays = 7,
            doses = listOf(2.5, 5.0, 7.5, 10.0, 12.5, 15.0), steps = listOf(LabelStep(2.5, 28), LabelStep(5.0, 28)), maxMg = 15.0,
            missed = MissedRule.WithinDays(4), minGapHours = 72, discardDays = 30, level = tirzepatide,
            trials = listOf(TrialResult("72-week trial, adults with obesity or overweight", 72, 3.1, 20.9, "15 mg")),
            labelRevised = "12/2026", setId = "487cd7e7-434c-4925-99fa-aa80b1cc776b",
        ),
        KnownMedicine(
            key = "trulicity", brand = "Trulicity", generic = "Dulaglutide", forms = listOf(Form.PEN), everyDays = 7,
            doses = listOf(0.75, 1.5, 3.0, 4.5), steps = listOf(LabelStep(0.75, 28), LabelStep(1.5, 28)), maxMg = 4.5,
            missed = MissedRule.DaysBeforeNext(3), minGapHours = 72, discardDays = null,
            labelRevised = "11/2026", setId = "463050bd-2b1c-40f5-b3c3-0a04bb433309",
        ),
        KnownMedicine(
            key = "victoza", brand = "Victoza", generic = "Liraglutide", forms = listOf(Form.PEN), everyDays = 1,
            doses = listOf(0.6, 1.2, 1.8), steps = listOf(LabelStep(0.6, 7), LabelStep(1.2, 7)), maxMg = 1.8,
            missed = MissedRule.SkipToNext, minGapHours = 12, discardDays = 30,
            labelRevised = "12/2026", setId = "5a9ef4ea-c76a-4d34-a604-27c5b505f5a4",
        ),
        KnownMedicine(
            key = "saxenda", brand = "Saxenda", generic = "Liraglutide", forms = listOf(Form.PEN), everyDays = 1,
            doses = listOf(0.6, 1.2, 1.8, 2.4, 3.0),
            steps = listOf(LabelStep(0.6, 7), LabelStep(1.2, 7), LabelStep(1.8, 7), LabelStep(2.4, 7), LabelStep(3.0, 7)), maxMg = 3.0,
            missed = MissedRule.SkipToNext, minGapHours = 12, discardDays = 30,
            labelRevised = "12/2026", setId = "3946d389-0926-4f77-a708-0acb8153b143",
        ),
        KnownMedicine(
            key = "ozempic_tablet", brand = "Ozempic tablet", generic = "Semaglutide", forms = listOf(Form.TABLET), everyDays = 1,
            doses = listOf(1.5, 4.0, 9.0, 25.0), steps = listOf(LabelStep(1.5, 30), LabelStep(4.0, 30)), maxMg = 25.0,
            missed = MissedRule.SkipToNext, minGapHours = 12, discardDays = null,
            labelRevised = "12/2026", setId = "27f15fac-7d98-4114-a2ec-92494a91da98",
        ),
        KnownMedicine(
            key = "rybelsus", brand = "Rybelsus", generic = "Semaglutide", forms = listOf(Form.TABLET), everyDays = 1,
            doses = listOf(3.0, 7.0, 14.0), steps = emptyList(), maxMg = 14.0,
            missed = MissedRule.AskLabel, minGapHours = 12, discardDays = null,
            labelRevised = "12/2026", setId = "27f15fac-7d98-4114-a2ec-92494a91da98",
        ),
        KnownMedicine(
            key = "wegovy_tablet", brand = "Wegovy tablet", generic = "Semaglutide", forms = listOf(Form.TABLET), everyDays = 1,
            doses = listOf(1.5, 4.0, 9.0, 25.0), steps = listOf(LabelStep(1.5, 30), LabelStep(4.0, 30), LabelStep(9.0, 30), LabelStep(25.0, 30)), maxMg = 25.0,
            missed = MissedRule.SkipToNext, minGapHours = 12, discardDays = null,
            labelRevised = "12/2026", setId = "ee06186f-2aa3-4990-a760-757579d8f77b",
        ),
        KnownMedicine(
            key = "foundayo", brand = "Foundayo", generic = "Orforglipron", forms = listOf(Form.TABLET), everyDays = 1,
            doses = listOf(0.8, 2.5, 5.5, 9.0, 14.5, 17.2), steps = listOf(LabelStep(0.8, 30), LabelStep(2.5, 30)), maxMg = 17.2,
            missed = MissedRule.SoonAsPossible, minGapHours = 12, discardDays = null,
            labelRevised = "12/2026", setId = "8ac446c5-feba-474f-a103-23facb9b5c62",
        ),
        // Compounded vials have no approved label, so nothing is pre-filled for them.
        KnownMedicine(
            key = "compound_sema", brand = "Compounded semaglutide", generic = "Semaglutide", forms = listOf(Form.VIAL), everyDays = 7,
            doses = emptyList(), steps = emptyList(), maxMg = null, missed = MissedRule.AskLabel, minGapHours = 48, discardDays = null, level = semaglutide,
        ),
        KnownMedicine(
            key = "compound_tirz", brand = "Compounded tirzepatide", generic = "Tirzepatide", forms = listOf(Form.VIAL), everyDays = 7,
            doses = emptyList(), steps = emptyList(), maxMg = null, missed = MissedRule.AskLabel, minGapHours = 72, discardDays = null, level = tirzepatide,
        ),
    )

    /** Anything not on the list. The person types the name, the dose and how often. */
    val other = KnownMedicine(
        key = "other", brand = "Something else", generic = "", forms = Form.entries.toList(), everyDays = 7, doses = emptyList(),
        steps = emptyList(), maxMg = null, missed = MissedRule.AskLabel, minGapHours = 48, discardDays = null,
    )

    fun find(key: String): KnownMedicine = all.firstOrNull { it.key == key } ?: other
}
