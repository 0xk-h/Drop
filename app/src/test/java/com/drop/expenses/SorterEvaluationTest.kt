package com.drop.expenses

import com.drop.expenses.data.Category
import com.drop.expenses.data.Category.*
import com.drop.expenses.sort.*
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Measures the sorter on realistic expenses. Run with --info to see the full report. */
class SorterEvaluationTest {
    private val off = 2f // a cutoff nothing can reach

    @Test
    fun `most unseen expenses land in the right group`() {
        report("tuning list", Expenses.tuning, Sorter(meaning = TestModel.matcher))
        report("fresh list, without Naive Bayes", Expenses.fresh, Sorter(meaning = TestModel.matcher, bayesCutoff = off))
        val accuracy = report("fresh list", Expenses.fresh, Sorter(meaning = TestModel.matcher))
        assertTrue("accuracy was $accuracy", accuracy >= 0.7)
    }

    @Test
    fun `corrections carry over to similar names`() {
        val taught = listOf("raju" to GROCERIES, "sharma" to FOOD, "sri balaji" to GROCERIES, "kumar garage" to TRANSPORT,
            "lakshmi" to RENT, "haircut" to HEALTH, "chit fund" to BILLS, "nandini" to GROCERIES)
        val later = listOf("raju store" to GROCERIES, "raju shop" to GROCERIES, "rajuu" to GROCERIES, "sharma ji" to FOOD, "sharma stall" to FOOD,
            "sri balaji stores" to GROCERIES, "shri balaji" to GROCERIES, "kumar" to TRANSPORT, "kumr garage" to TRANSPORT, "lakshmi aunty" to RENT,
            "laxmi" to RENT, "hair cut" to HEALTH, "haircut and shave" to HEALTH, "chitfund" to BILLS, "chit fund december" to BILLS, "nandini booth" to GROCERIES)
        val sorter = Sorter(taught, TestModel.matcher)
        val right = later.count { (text, want) -> sorter.sort(text).category == want }
        assertTrue("$right of ${later.size}", right >= 14)
    }

    private fun report(name: String, list: List<Pair<String, Category>>, sorter: Sorter): Double {
        val results = list.map { (text, want) -> Triple(text, want, sorter.sort(text)) }
        val right = results.count { it.second == it.third.category }
        println("== $name: $right/${results.size}")
        for (step in Step.entries) {
            val answered = results.filter { it.third.by == step }
            if (answered.isNotEmpty()) println("   $step ${answered.count { it.second == it.third.category }}/${answered.size}")
        }
        results.filter { it.second != it.third.category }
            .forEach { println("   MISS ${it.first}: wanted ${it.second}, got ${it.third.category} by ${it.third.by}") }
        return right.toDouble() / results.size
    }
}

object TestModel {
    private val dir = File("src/main/assets/minilm")
    val embedder by lazy { MiniLm(File(System.getenv("DROP_TEST_MODEL") ?: "$dir/model.onnx").readBytes(), File(dir, "vocab.txt").readLines()) }
    val matcher by lazy { MeaningMatcher(embedder, StarterList.training) }
}

/** Written the way people type them. Kept separate from the starter list on purpose. */
object Expenses {
    private fun items(category: Category, text: String) =
        text.split(',').map(String::trim).filter(String::isNotEmpty).map { it to category }

    val tuning: List<Pair<String, Category>> =
        items(FOOD, """zomatto order, swigy dinner, chicken biriyani, butter chicken, masala dosa, pizza hut, filter coffee, cofee,
            veg thali, burger king, pani puri, chowmein, lunch with team, fried rice, donuts, waffles, lassi, mutton curry,
            croissant, paratha, bubble tea, kebab, ramen, omelette, cold drink""") +
        items(GROCERIES, """vegtables, 1kg rice, milk packet, carrots, spinach, cabbage, mangoes, garlic and ginger, washing powder,
            hand wash, olive oil, wheat flour, yogurt, big basket order, peanut butter, frozen peas, tissue paper, turmeric, oats, lemons""") +
        items(TRANSPORT, """uber to airport, ola cab, petrol 500, auto to station, bike petrol, parkng, car insurance claim repair, tyre change,
            metro ticket, rapido bike, flat tire, brake pads, fuel refill, share auto, bike chain, ev charging, uber office""") +
        items(SHOPPING, """earbuds, amazon order, new shoes, hoodie, wallet, belt, smartwatch, power bank, backpack, formal shirts, bluetooth speaker,
            birthday gift for mom, sofa, pillow, lipstick, earrings, usb cable, ipad, pressure cooker, slippers, tshirts, cricket bat""") +
        items(BILLS, """electricty bill, current bill, wifi bill, jio recharge, airtel bill, car loan emi, health insurance premium, lpg cylinder,
            google one storage, mobile bill, property tax, credit card payment, bank fee, water tanker""") +
        items(RENT, "rent for december, flat rent, pg fees, house deposit, landlord payment, society charges, shop rent, office lease") +
        items(HEALTH, """paracetamol, doctor visit, dental cleaning, mri scan, gym membership, whey protein, eye drops, contact lenses, blood pressure monitor,
            antibiotics, vitamin d, counselling session, ointment, dermatologist, crocin tablet, root canal""") +
        items(ENTERTAINMENT, """netflix subscription, movie tickets, spotify premium, ipl tickets, ps5 game, stand up comedy, amusement park, go karting,
            whiskey, karaoke, pubg uc, avengers movie, dj night, escape room, zoo entry""") +
        items(EDUCATION, """udemy course, math tuition, python book, ielts exam, notebooks, guitar lessons, semester fee, dictionary, geometry box,
            coding bootcamp, highlighters, project printout, aws certification""") +
        items(TRAVEL, """flight to delhi, goa trip, hotel in manali, visa fee, train to chennai, airbnb booking, houseboat stay, travel insurance,
            boarding pass, paragliding, scuba diving, ooty bus ticket, passport renewal""") +
        items(OTHER, "misc, stuff, xyz, raju, donation to temple, haircut, lost bet, asdf, paid back suresh, sharma") +
        items(FOOD, "chole bhature, french fries, cappuccino, lunch at office, thai curry, vada pav, hot chocolate, dinner with friends, mango shake, maggi") +
        items(GROCERIES, "cauliflower, basmati rice 5kg, dozen eggs, cashew nuts, floor cleaner, honey, green chillies, amul butter, bathing soap") +
        items(TRANSPORT, "uber home, scooty petrol, wheel alignment, cab to mall, highway toll, bike insurance and service, clutch wire, metro recharge") +
        items(SHOPPING, "winter jacket, raincoat, trimmer, airpods, nike shoes, mattress, wall clock, water bottle, necklace, gaming mouse") +
        items(BILLS, "bsnl bill, electricity november, home loan, lic premium, broadband renewal, gas booking, vi recharge, traffic fine") +
        items(RENT, "november rent, room advance, house owner, apartment maintenance") +
        items(HEALTH, "cough medicine, ecg, dolo 650, tooth filling, protein bar, ayurvedic oil massage, physio, blood sugar test") +
        items(ENTERTAINMENT, "imax ticket, disney hotstar, water park, xbox game pass, beers with friends, snooker, music festival, pottery workshop") +
        items(EDUCATION, "chemistry tuition, gate coaching, pen, drawing book, spoken english class, college admission, data science course, driving school") +
        items(TRAVEL, "bus to bangalore, kerala trip, flight tickets, resort booking, tent camping, airport lounge, eurail pass, hotel room") +
        items(OTHER, "random, qwerty, priya, lost cash, charity")

    /** Written after tuning finished; don't adjust the starter list to fit these. */
    val fresh: List<Pair<String, Category>> =
        items(FOOD, "rajma chawal, grilled fish, espresso, team lunch, garlic bread, pav bhaji, rasmalai, fish and chips, buttermilk, chicken 65") +
        items(GROCERIES, "beetroot, sona masoori rice, brown eggs, almonds, toilet cleaner, maple syrup, capsicum, cheese slices, face wash, sunflower oil") +
        items(TRANSPORT, "uber to work, activa petrol, car polish, cab from station, bridge toll, air filter, namma yatri, side mirror, cycle repair") +
        items(SHOPPING, "leather jacket, cap, iron box, galaxy buds, puma shoes, study table, photo frame, tripod, anklet, webcam, lunch box") +
        items(BILLS, "act fibernet, eb bill, education loan, term insurance, tata sky, indane gas, prepaid plan, parking fine, icloud") +
        items(RENT, "january rent, pg advance, landlord, flat maintenance, rent agreement") +
        items(HEALTH, "cetirizine, thyroid test, vicks, wisdom tooth, creatine, cardiologist, knee brace, multivitamin, pilates") +
        items(ENTERTAINMENT, "inox ticket, sony liv, trampoline park, nintendo game, cocktails, laser tag, edm festival, chess set, paintball") +
        items(EDUCATION, "physics tuition, upsc coaching, eraser, sketchbook, french class, hostel exam fees, machine learning course, piano class, neet books") +
        items(TRAVEL, "bus to mumbai, ladakh trip, air india, homestay booking, sleeping bag, excess baggage, train to delhi, hostel in bali, tour guide") +
        items(OTHER, "idk, blah, deepak, tailor, temple, lottery, given to anita")
}
