package com.drop.expenses.sort

import com.drop.expenses.data.Category
import com.drop.expenses.data.Category.*

/** What the app knows before you've corrected anything. */
object StarterList {
    private fun list(text: String) = text.split(',', '\n').map(::normalize).filter(String::isNotEmpty)

    /** Names and words that almost always mean one group. Longest match wins. */
    val rules: Map<String, Category> = buildMap {
        fun rule(category: Category, text: String) = list(text).forEach { phrase ->
            check(put(phrase, category) == null) { "'$phrase' is listed twice" }
        }
        rule(FOOD, """
            swiggy, zomato, uber eats, doordash, dominos, pizza, burger, mcdonalds, kfc, starbucks, subway sandwich,
            biryani, dosa, idli, samosa, coffee, tea, chai, lunch, dinner, breakfast, brunch, restaurant, cafe,
            snack, snacks, ice cream, sandwich, juice, shawarma, noodles, bakery, food, cake, momos, parotta, meals, fried rice, butter chicken""")
        rule(GROCERIES, """
            grocery, groceries, supermarket, bigbasket, blinkit, zepto, instamart, dmart, vegetables, veggies, fruits,
            milk, eggs, rice, atta, dal, bread, sugar, cooking oil, detergent, walmart, chicken breast, paneer, curd, onions""")
        rule(TRANSPORT, """
            uber, ola, rapido, lyft, cab, taxi, auto, autorickshaw, bus, metro, petrol, diesel, fuel, gas station, parking,
            toll, fastag, bike service, car service, car wash, puncture, local train, metro card, bus pass""")
        rule(SHOPPING, """
            amazon, flipkart, myntra, ajio, meesho, ikea, zara, decathlon, clothes, shirt, tshirt, t shirt, jeans, shoes,
            sneakers, dress, jacket, watch, headphones, laptop, phone case, charger, furniture, perfume, bag, saree""")
        rule(BILLS, """
            electricity, electricity bill, water bill, gas bill, gas cylinder, wifi, broadband, internet bill, phone bill,
            mobile recharge, recharge, jio, airtel, insurance, emi, loan, credit card bill, income tax, dth, postpaid""")
        rule(RENT, "rent, house rent, room rent, pg rent, hostel fees, maintenance charge, society maintenance, security deposit")
        rule(HEALTH, """
            doctor, hospital, medicine, medicines, pharmacy, medical, clinic, dentist, apollo, pharmeasy, gym, blood test,
            tablets, vaccine, physiotherapy, eye test, health checkup, protein powder""")
        rule(ENTERTAINMENT, """
            netflix, spotify, hotstar, prime video, youtube premium, movie, movies, cinema, bookmyshow, pvr, concert,
            playstation, steam, video game, bowling, party, disney plus""")
        rule(EDUCATION, """
            udemy, coursera, course, tuition, books, textbook, exam fee, school fees, college fees, stationery, notebook,
            tutorial, kindle, semester fees""")
        rule(TRAVEL, """
            flight, flights, hotel, airbnb, oyo, makemytrip, indigo, irctc, train ticket, train tickets, bus ticket, visa,
            trip, resort, vacation, luggage, redbus, passport""")
    }

    /** Extra examples for the two models, so they learn each group's meaning and not just the rule words. */
    val examples: Map<Category, List<String>> = mapOf(
        FOOD to list("""
            eating out at a restaurant, takeaway food order, street food, fried chicken, pasta, evening snacks,
            soft drink, chocolate, dessert, milkshake, sweets, barbecue, curry, sushi, tacos, soup, food court, tiffin, canteen,
            vada pav, chaat, bhel puri, naan, roti sabzi, poha, upma, paneer tikka, tandoori, thali, mess bill, kulfi, lemonade, energy drink,
            smoothie, cookies, popcorn, chips, instant noodles, salad, steak, wrap, dumplings, dine out with friends"""),
        GROCERIES to list("""
            weekly groceries from the store, kitchen ingredients, fresh vegetables and fruit, tomatoes, potatoes, bananas, apples,
            flour, spices, salt, cheese, butter, fish, meat, dish soap, toilet paper, toothpaste, shampoo, cereal, lentils, kirana store,
            honey, jam, ghee, dry fruits, nuts, cucumber, beans, chillies, coriander, ginger, garlic, oranges, grapes, watermelon, soap,
            floor cleaner, garbage bags, dishwashing liquid, sanitary pads, diapers, pet food, tea powder, coffee powder, pickles, papad"""),
        TRANSPORT to list("""
            ride to the office, daily commute, fuel for the car, rickshaw ride, car repair, engine oil, bike tyre, scooter repair,
            train to work, driver, vehicle servicing, bicycle rental, helmet, car parts, brakes, car battery, electric vehicle charging, parking spot,
            wheel alignment, clutch, spark plug, puncture repair, headlight, seat cover, two wheeler service, car rental, ferry, tram,
            driver tip, vehicle registration, pollution certificate, mechanic, garage"""),
        SHOPPING to list("""
            online shopping, new clothes, electronics gadget, trousers, kurta, socks, handbag, jewellery, sunglasses, makeup,
            keyboard, mouse, monitor, mobile phone, table, chair, bedsheet, curtains, lamp, home decor, kitchen appliance, toy, gift, cookware, cable, tablet computer, phone accessory, speaker, camera, purse, sports equipment, cosmetics,
            trimmer, hair dryer, water bottle, umbrella, raincoat, sweater, blanket, towels, mattress, mixer grinder, vacuum cleaner, fan,
            television, refrigerator, washing machine, air conditioner, tools, light bulb, plants and pots, ring, bracelet, watch strap"""),
        BILLS to list("""
            monthly utility bill, power bill, internet connection, phone plan, water supply, cooking gas refill, loan repayment,
            insurance premium, tax payment, bank charges, sim card, cable tv, subscription for cloud storage,
            traffic fine, penalty, late fee, home loan, personal loan, gas booking, mutual fund sip, life insurance, bank transfer fee,
            newspaper bill, municipality tax, data pack, lawyer fee, courier charges"""),
        RENT to list("monthly house rent, apartment rent to landlord, flat deposit, housing society fees, paying guest accommodation, lease, room advance, house owner payment, flatmate share of rent, brokerage for house, monthly room payment"),
        HEALTH to list("""
            doctor consultation, medicine from the pharmacy, hospital bill, dental treatment, lab test, x ray scan, vitamins, bandage,
            fitness membership, yoga class, therapy session, spectacles, cough syrup, surgery, skin treatment, optician, medical device, painkiller,
            sugar test, thermometer, inhaler, ecg, ultrasound, braces, ayurvedic treatment, massage, nutrition supplement, fever tablets,
            face mask, sanitizer, first aid, psychologist, health insurance claim, crutches"""),
        ENTERTAINMENT to list("""
            movie night, streaming subscription, music concert, theme park, gaming, arcade, comedy show, football match tickets,
            pub and drinks, beer, night club, museum entry, board game, hobby, racing track, cricket match, fun activity with friends, sports event,
            cinema ticket, music festival, water park, video game subscription, pool and snooker, magic show, theatre play, wine, vodka,
            badminton court booking, swimming pool, turf booking, picnic, fair, circus, in game purchase, dance show"""),
        EDUCATION to list("""
            online course, school supplies, college tuition, exam registration, coaching class, pens and pencils, novel, library membership,
            workshop, certification, language lessons, training, programming class, printing and photocopy, reference book, school geometry set, marker pen,
            driving school, admission fee, entrance exam coaching, drawing book, art supplies for school, calculator, music lessons, seminar,
            conference ticket, study material, private tutor, research paper, spoken english class, school uniform, e book"""),
        TRAVEL to list("""
            plane tickets, hotel booking, holiday trip, airport, sightseeing tour, beach vacation, hostel stay abroad, travel agency,
            trekking trip, suitcase, long distance train journey, cruise, homestay, airline fee, train to another city, adventure sports on holiday,
            rail pass, airport lounge, camping, bus to another city, travel insurance, foreign currency exchange, tourist guide, road trip,
            hill station stay, pilgrimage, safari, cabin baggage fee, travel sim, honeymoon"""),
    )

    /** Every phrase the models start from. */
    val training: List<Pair<String, Category>> =
        rules.map { it.key to it.value } + examples.flatMap { (c, items) -> items.map { it to c } }
}
