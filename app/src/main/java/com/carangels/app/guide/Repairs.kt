package com.carangels.app.guide

import com.carangels.app.guide.Procedures.BRAKE
import com.carangels.app.guide.Procedures.DUST
import com.carangels.app.guide.Procedures.FIRE
import com.carangels.app.guide.Procedures.STANDS

/** The larger repairs that are not part of a service. They are for parts that are renewed or overhauled, not only checked. */
internal object Repairs {
    private val WATER_PUMP = Procedure(
        key = "WATER_PUMP",
        name = "Replace the water pump",
        settings = "water pump coolant bolts capacity",
        safety = listOf(
            "Never open the cooling system while the engine is hot. Steam and boiling water shoot out.",
            "Coolant is poisonous and tastes sweet. Keep people and animals away from it and wipe up every drop.",
            "Take the ignition key out and disconnect the earth cable of the battery before your hands go near the fan and the belts.",
        ),
        tools = listOf(
            "Sockets and ring spanners that fit without play",
            "Drain pan",
            "Scraper of plastic or wood, and a brass brush",
            "Torque wrench",
            "Straightedge and a lamp",
        ),
        parts = listOf(
            "Water pump",
            "Gasket or sealing ring for the pump, and the sealant the manual names",
            "Drive belt and hoses if they are cracked or soft",
            "Antifreeze of the type in the manual and distilled water",
        ),
        stages = listOf(
            "Find the pump: it sits on the front of the engine behind the fan or a belt pulley, or behind the cover of the timing belt. If the timing belt drives it, do this job together with that belt and with the manual of the engine.",
            "Drain the coolant from the cold engine at the radiator into the pan. Take the lower hose off the pump. Loosen a stuck hose by turning it, or cut it open lengthwise when you renew it anyway.",
            "Make room: loosen the belt, take off the fan and the pulley, and the fan shroud if needed. Hold the pulley with the old belt while you loosen its bolts. Keep a fan with a viscous clutch upright.",
            "Undo the bolts of the pump a little at a time, one opposite the other. They often have different lengths and some reach into the water: push each one through a piece of card with the outline of the pump, so it goes back to its place.",
            "Free the pump with light taps of a rubber mallet on its housing. Do not lever between the sealing faces. Coolant is still behind it, so hold the pan underneath.",
            "Scrape both sealing faces clean without scratching the metal, and stuff a cloth in the opening so nothing falls in. Lay the straightedge across the face. Look into the housing for rust and sludge. Clean the threads of the bolts and holes.",
            "Compare the new pump with the old one: the holes, the height of the flange and the shape of the blades. Turn its shaft: it must run smoothly without play. Lay the gasket on dry or with the sealant the manual names, in a thin film.",
            "Set the pump on straight, start every bolt by hand in its own hole, then tighten them crosswise in two or three rounds to the torque. Turn the shaft again: it must not rub.",
            "Fit the pulley, the fan, the belt and the hose, and tension the belt. Fill in coolant slowly with the bleed screws and the heater open, run the engine with the cap loose until the thermostat opens, top up and close the cap.",
        ),
        checks = listOf(
            "No drop comes from the pump, its gasket and the hoses, cold and warm.",
            "The temperature stays normal on a test drive.",
            "The belt runs straight and quietly.",
            "The level is right again when the engine has cooled down completely.",
        ),
        words = """water ?pumps?|coolant pumps?|pompes? (?:à|a) eau|bombas? de(?:l)? agua|pomp[ae] (?:dell['’]\s?|d['’])?acqua|wasserpumpe|kühlmittelpumpe""",
    )

    private val THERMOSTAT = Procedure(
        key = "THERMOSTAT",
        name = "Replace the thermostat and the radiator hoses",
        settings = "thermostat housing coolant bolts capacity temperature",
        safety = listOf(
            "Never open the cooling system while the engine is hot. Steam and boiling water shoot out.",
            "Coolant is poisonous and tastes sweet. Keep people and animals away from it and wipe up every drop.",
        ),
        tools = listOf(
            "Socket or ring spanner for the bolts of the housing",
            "Screwdriver or pliers for the hose clips",
            "Drain pan",
            "Scraper of plastic or wood",
            "Torque wrench",
            "Pot with water and a thermometer to test the thermostat",
        ),
        parts = listOf(
            "Thermostat with the opening temperature from the manual",
            "Gasket or sealing ring for the housing",
            "Radiator hoses and new clips",
            "Antifreeze of the type in the manual and distilled water",
        ),
        stages = listOf(
            "Find the housing: follow the upper radiator hose to the engine. On some engines the thermostat sits in the lower hose or in the water pump. Take a photo of the hoses and clips.",
            "Drain so much coolant from the cold engine that the level is below the housing. Loosen the clips and take the hose off with a turning movement. Do not lever at the neck of the radiator: old soldered brass and plastic break easily.",
            "Undo the bolts of the housing evenly. If one is stuck, put penetrating oil on it, wait, and turn it to and fro: these bolts are often corroded and break off. Lift the cover with light taps.",
            "Note which way round the thermostat sits: the side with the spring and the wax capsule points towards the engine. Note the position of the small air hole or the pin as well, usually at the top.",
            "Scrape both sealing faces clean and stuff a cloth in the opening. Look at the cover for pits and cracks. Clean the necks where the hoses sit from rust and old rubber.",
            "Test the new thermostat: hang it in the pot of water and heat it. It has to be closed when cold and open wide when the water boils. Compare the temperature stamped on it with the manual.",
            "Put the thermostat into its recess with the capsule towards the engine and the air hole at the top. Lay the new gasket on, set the cover on straight and tighten the bolts evenly to the torque. When the cover does not lie flat, the thermostat has slipped out of its recess.",
            "Push the hoses fully over the beads, set the clips behind the beads and tighten them. Fill in coolant slowly, let the engine warm up with the cap loose and the heater on hot, squeeze the hose to move the air, top up and close the cap.",
        ),
        checks = listOf(
            "The upper hose stays cool at first and then gets hot quickly: the thermostat opens.",
            "The housing and all hoses are dry with a warm engine.",
            "The temperature stays normal, and the heater blows hot.",
        ),
        words = """thermostats?(?!\p{L})|(?:radiator|coolant|cooling|heater) hoses?|durites?(?: (?:de|du) (?:radiateur|refroidissement|chauffage))?|termostatos?(?!\p{L})|termostati(?!\p{L})|manguitos? del? (?:radiador|refrigera|calefac)|manicott[oi] del (?:radiatore|raffredd)|kühlerschl[aä]uch|kühlwasserschl[aä]uch""",
        except = """brake|fuel|frein|essence|carburant""",
    )

    private val BRAKE_DISCS = Procedure(
        key = "BRAKE_DISCS",
        name = "Replace the brake discs",
        settings = "brake disc caliper bolts thickness run-out",
        safety = listOf(
            BRAKE,
            DUST,
            STANDS,
            "Always renew the discs of both wheels of an axle, and fit new pads with them.",
        ),
        tools = listOf(
            "Wheel brace and a torque wrench",
            "Socket or key for the bolts of the caliper carrier",
            "Impact driver or a fitting key for the small screw of the disc",
            "Wire to hang up the caliper",
            "Wire brush, brake cleaner and cloths",
            "Dial gauge if the manual gives a limit for the wobble",
        ),
        parts = listOf(
            "Two brake discs of the right diameter and thickness",
            "Set of brake pads for the axle",
            "New bolts for the caliper carrier when the manual wants them",
            "New split pin and grease when the disc is one piece with the hub",
        ),
        stages = listOf(
            "Loosen the wheel nuts a little on the ground, lift and secure the car and take the wheel off. Do one side at a time.",
            "Take the pads out as for renewing the pads. Undo the two strong bolts that hold the caliper to the steering knuckle or the axle, lift the caliper off and hang it up with the wire. The hose must not carry any weight.",
            "Measure the old disc and look at how it is held: with a small screw in the hub, only by the wheel, or as one piece with the hub. In the last case take off the grease cap, the split pin and the hub nut, and pull the disc off together with the bearing.",
            "Take the disc off. If it is rusted on, put penetrating oil round the hub and hit it from behind with a rubber mallet, a little further round each time. When it has two threaded holes, press it off evenly with two bolts.",
            "Clean the face of the hub with the wire brush down to bare metal: a crumb of rust makes the disc wobble and the pedal shake. Put a very thin film of copper-free anti-seize paste round the centre only.",
            "Clean the protective oil off the new disc with brake cleaner on both sides and do not touch the braking faces any more. Set it on flat and fit its screw. With a hub disc, grease and adjust the bearing as the manual says and fit a new split pin.",
            "Hold the disc with two wheel nuts and turn it. With the dial gauge near the edge measure the wobble and compare it with the manual. Without a gauge, watch the gap to the caliper: it must stay the same all round.",
            "Press the pistons back, set the caliper over the disc, tighten its bolts to the torque and fit the new pads. Press the pedal with short strokes until it is firm, and top up the fluid.",
            "Do the other side in the same way. Fit the wheels and tighten the nuts crosswise to the torque with the car on the ground.",
        ),
        checks = listOf(
            "The pedal is firm before the car moves and does not shake when braking.",
            "The wheel turns freely with a light rubbing at most.",
            "Bed in discs and pads: some gentle stops with pauses for cooling, no hard braking at first.",
            "Check the wheel nuts again after the first drive.",
        ),
        words = """brake dis[ck]s?|brake rotors?|dis[ck] brake rotors?|disques? de freins?|discos? de frenos?|disc(?:o|hi) (?:dei |del |di )?fren[oi]|bremsscheibe""",
    )

    private val BRAKE_CYLINDERS = Procedure(
        key = "BRAKE_CYLINDERS",
        name = "Overhaul or replace a brake caliper or wheel cylinder",
        settings = "brake caliper wheel cylinder piston bolts hose union",
        safety = listOf(
            BRAKE,
            DUST,
            STANDS,
            "Brake fluid takes off paint and burns the eyes. Wear glasses and gloves and rinse spilled fluid with plenty of water.",
            "Never put your fingers in front of a piston that is pressed out with air. It shoots out with great force.",
        ),
        tools = listOf(
            "Brake pipe spanner that grips the union on most of its sides",
            "Plug or clamp for the hose",
            "Torque wrench",
            "Plastic or wooden pick for the seals",
            "Clean tray, lint-free cloths and fresh brake fluid for washing",
            "Bleeding hose and bottle",
        ),
        parts = listOf(
            "Repair kit with seals and dust caps for this caliper or cylinder, or the new part",
            "Pistons if the old ones are pitted",
            "New copper sealing rings for a hose with a hollow bolt",
            "Brake fluid of the type on the reservoir cap",
        ),
        stages = listOf(
            "Lift and secure the car, take the wheel off, and take out the pads, or the drum and the shoes. Clean the area with brake cleaner. Loosen the union of the hose or the pipe a quarter of a turn while the part is still bolted on.",
            "Lay a piece of foil under the cap of the reservoir, so less fluid runs out. Undo the union, close the pipe with the plug, and unbolt the caliper or the wheel cylinder. A rusted pipe union has to turn on the pipe, or the pipe twists off: use penetrating oil and patience.",
            "Press the pistons out carefully: put a piece of wood in front of them and use little air at the hole for the pipe. Mark which piston belongs where. Do not separate the halves of a caliper unless the manual allows it.",
            "Lift the old seals out with the plastic pick, never with steel. Wash all parts only with fresh brake fluid or brake cleaner. Mineral oil and petrol make the seals swell.",
            "Look at the pistons and the bores under a lamp. Light stains can be polished off. Rust pits and scratches where the seal runs mean a new piston, or a new cylinder.",
            "Wet the new seals and the bores with fresh brake fluid. Lay the seals into their grooves without twisting them, with the lip towards the pressure side at a wheel cylinder. Push the pistons in straight with your fingers. If one tilts, take it out and begin again.",
            "Fit the dust caps into their grooves, bolt the part on to the torque, and connect the hose or the pipe: start the union by hand for several turns, use new sealing rings at a hollow bolt, then tighten to the torque. The hose must not be twisted in any position of the steering.",
            "Fit the pads, or the shoes and the drum. Fill the reservoir, take out the foil, and bleed this wheel until no more bubbles come, then the others in the order of the manual. Overhaul the other side of the axle as well: it is as old.",
        ),
        checks = listOf(
            "The pedal is firm and high and does not sink while you press it hard for a minute.",
            "The union, the hose and the dust caps are dry after the pedal was pressed hard.",
            "The wheel turns freely again after braking.",
            "The car brakes straight at walking pace, then on an empty road.",
        ),
        words = """(?:brake )?calipers?|wheel cylinders?|étriers?(?!\p{L})|cylindres? de roues?|pinzas? de(?:l)? frenos?|bomb[ií]n(?:es)? de(?: la)?(?: rueda| freno)|pinz[ae] (?:dei |del |di )?fren[oi]|cilindrett[oi]|bremss[aä]ttel|rad(?:brems)?zylinder""",
    )

    private val DAMPERS = Procedure(
        key = "DAMPERS",
        name = "Replace the shock absorbers",
        settings = "shock absorber damper strut nut bolts",
        safety = listOf(
            STANDS,
            "A suspension strut holds a compressed spring with enormous force. Never undo its centre nut without a spring compressor that fits, or give the strut to a garage.",
            "The damper often limits how far the axle can drop. Support the axle or the arm with a jack before you undo it.",
        ),
        tools = listOf(
            "Spanners and sockets, and a key to hold the piston rod",
            "Jack for the axle or the arm, and axle stands",
            "Penetrating oil and a wire brush",
            "Spring compressor, only for a suspension strut",
            "Torque wrench",
        ),
        parts = listOf(
            "Shock absorbers, always both of an axle",
            "Rubber bushes, washers and new self-locking nuts",
            "Top mounts and rubber stops if they are cracked",
        ),
        stages = listOf(
            "Measure the height of the car at all four wheel arches and write it down. Loosen the wheel nuts, lift and secure the car and take the wheel off. Put penetrating oil on the nuts of the damper and let it work.",
            "Set the jack under the axle or the lower arm and lift it a little, until the spring carries some of the weight. The damper is then without tension.",
            "Undo the upper fixing: in the boot, under the bonnet or at the chassis. Hold the piston rod with the key while you turn the nut. Lay out washers and rubbers in their order and take a photo.",
            "Undo the lower fixing and pull the damper out. Unclip a brake hose or a cable that is fixed to it first. With a lever damper, disconnect the link and unbolt the housing.",
            "With a suspension strut, mark the position of the spring, compress it evenly with the compressor until its seats are free, and only then undo the centre nut. Move the spring, the mount and the rubber stop to the new strut in the same position.",
            "Compare the new damper with the old one: length, fixings, bushes. Hold it upright and push it in and out several times over its whole length until it works without empty travel. That moves the air out of it.",
            "Fit the damper with the rubbers and washers as in your photo. Turn the nuts on by hand. Tighten nuts on plain rubbers only until the rubber bulges a little, or as far as the manual says.",
            "Fit the wheel and lower the car. Roll it to and fro, press it down a few times, and only now tighten the bolts through rubber bushes to the torque. Tightened in the air, the bushes tear.",
        ),
        checks = listOf(
            "The car swings up once after you press a corner down and then rests.",
            "Nothing knocks on a rough road.",
            "Both sides have the same height as before.",
            "Have the wheel alignment measured after work on a strut.",
        ),
        words = """shock[ -]?absorbers?|shocks?(?!\p{L})|dampers?(?!\p{L})|(?:suspension |macpherson |front |rear )struts?|amortisseurs?|jambes? de (?:force|suspension)|amortiguador|ammortizzator|stoßdämpfer|federbein""",
        except = """vibration|crank|harmonic|torsion""",
    )

    private val ALTERNATOR = Procedure(
        key = "ALTERNATOR",
        name = "Replace the alternator or the dynamo",
        settings = "alternator dynamo generator bolts output voltage",
        safety = listOf(
            "Disconnect the earth cable of the battery first. The thick cable of the alternator always carries current and burns metal and skin when it touches the body.",
            "Never disconnect the battery or the alternator while the engine runs. The voltage destroys the electronics.",
        ),
        tools = listOf(
            "Spanners and sockets",
            "Bar of wood or a padded lever",
            "Voltmeter",
            "Wire brush and contact spray",
            "Torque wrench",
            "Tape and a pen for the cables",
        ),
        parts = listOf(
            "Alternator or dynamo with the same voltage, polarity and running direction",
            "Drive belt",
            "Brushes or a regulator, if only these are worn",
        ),
        stages = listOf(
            "Test before you take it out. With a charged battery and the engine at a fast idle, the voltage at the battery has to rise clearly. If not, look at the belt, the plugs, the charge lamp and the earth strap first: they fail more often than the alternator.",
            "Disconnect the earth cable of the battery. Mark every cable at the alternator with tape, take a photo, and undo them. Keep the nuts and the insulating washers together.",
            "Loosen the pivot bolt and the bolt in the slotted bracket, swing the alternator towards the engine and take the belt off. Hold the alternator and take both bolts out. Note where spacers sit.",
            "Compare the new part with the old one: fixings, pulley, connections, polarity. Move the pulley to the new part if needed: it must have the same width and stand in the same line. Turn the shaft: it runs without noise.",
            "If only the brushes are worn, take the holder off, clean the slip rings or the commutator with fine paper and fit new brushes that move freely in their guides.",
            "Hang the alternator in with both bolts and the spacers. Clean the contact between housing and engine, because the current flows back there. Lay the belt on, pull the alternator outwards at its strong front housing and tighten the bolts to the torque.",
            "Clean the cable lugs and connect them as in your photo, with the insulating washers and the rubber cap over the thick cable. No cable may touch the exhaust or the belt. A dynamo that was changed has to be polarised as the manual says before the first start.",
            "Connect the battery and start the engine. Measure the voltage at the battery at a fast idle, first without and then with the lights and the blower. Compare it with the manual.",
        ),
        checks = listOf(
            "The charge lamp lights with the ignition on and goes out above idle.",
            "The voltage also holds with the lights on.",
            "The belt runs straight and quietly.",
            "The cables are cool after a drive.",
        ),
        words = """alternat(?:ors?|eurs?|ore|ori)(?!\p{L})|alternador|dynamos?(?!\p{L})|dinamos?(?!\p{L})|generators?(?!\p{L})|génératrices?|lichtmaschine""",
    )

    private val STARTER = Procedure(
        key = "STARTER",
        name = "Replace the starter motor",
        settings = "starter motor bolts",
        safety = listOf(
            "Disconnect the earth cable of the battery first. The thick cable at the starter always carries current and has no fuse.",
            STANDS,
            "The starter is heavy. Support it before you take out the last bolt.",
        ),
        tools = listOf(
            "Spanners, sockets and a long extension",
            "Voltmeter",
            "Wire brush and contact spray",
            "Torque wrench",
            "Tape and a pen for the cables",
        ),
        parts = listOf(
            "Starter motor of the same type, with the same number of teeth",
            "New nuts and washers for the cables if they are corroded",
        ),
        stages = listOf(
            "Test first. When the starter only clicks or turns slowly, measure the voltage at the battery and directly at the starter while a helper turns the key. A large difference means bad cables or terminals, not a bad starter. Look at the earth strap between the engine and the body.",
            "Disconnect the earth cable of the battery. Find the starter: it sits at the bell housing, where the engine and the gearbox meet. Lift and secure the car when you only reach it from below.",
            "Mark the cables with tape and take a photo. Undo the thick cable and the thin one of the solenoid. Take away heat shields or a bracket that are in the way.",
            "Loosen the bolts at the bell housing. Often one of them can only be reached from the gearbox side with the long extension. Hold the starter, take the last bolt out and draw the starter out straight. Keep shims and note their number.",
            "Look through the opening at the ring gear of the flywheel with a lamp, and turn the engine by hand at the crankshaft. Worn or broken teeth in one place make every new starter grate.",
            "Compare the new starter with the old one: teeth, flange, direction and connections. Clean the flange and the face of the bell housing to bare metal, because the current flows back there.",
            "Push the starter in straight with its shims, start the bolts by hand and tighten them to the torque. Connect the cables as in your photo, tight and clean, with the rubber caps on. Fit the heat shield.",
            "Connect the battery, put the gearbox in neutral and start several times. If it grates, stop at once, and look at the shims and the teeth again.",
        ),
        checks = listOf(
            "The starter engages without grating and turns quickly.",
            "It stops as soon as you let go of the key.",
            "The cables do not get hot and touch nothing.",
        ),
        words = """starters?(?!\p{L})(?! (?:ring|relay))|démarreurs?|motor(?:es)? de arranque|motorin[oi] (?:di |d['’])\s?avviamento|anlasser""",
    )

    private val CLUTCH_PLATE = Procedure(
        key = "CLUTCH_PLATE",
        name = "Replace the clutch",
        settings = "clutch pressure plate flywheel bell housing bolts",
        safety = listOf(
            STANDS,
            "A gearbox is heavy and tips easily. Use a transmission jack and a helper, and never lie under it while it is loose.",
            "Old clutch linings can contain asbestos. Do not blow the dust away. Wet it, wipe it up and wear a mask.",
        ),
        tools = listOf(
            "Transmission jack or a trolley jack with a wide support",
            "Jack and a block of wood to support the engine",
            "Sockets with long extensions",
            "Centring tool for the clutch plate",
            "Torque wrench",
            "Tool to lock the flywheel",
            "Straightedge and feeler gauges",
        ),
        parts = listOf(
            "Clutch plate, pressure plate and release bearing as a set",
            "Pilot bearing in the crankshaft",
            "Shaft seals of the crankshaft and the gearbox if they are damp",
            "New bolts for the flywheel or the pressure plate when the manual wants them",
            "Gearbox oil if it has to be drained",
        ),
        stages = listOf(
            "Read in the manual whether the gearbox comes out alone or with the engine. Disconnect the battery. Take off or disconnect in order: gear lever, propeller shaft or drive shafts with marks for their position, speedometer cable, clutch cable or slave cylinder, reversing light, starter, exhaust pipe where it is in the way.",
            "Support the engine under the oil sump with a jack and a wide block of wood. Set the transmission jack under the gearbox and strap it on. Undo the gearbox mount and the crossmember.",
            "Undo the bolts of the bell housing and note their lengths. Draw the gearbox back absolutely straight until the shaft is out of the clutch plate, then lower it. It must never hang on the shaft: that bends the clutch plate.",
            "Mark the pressure plate against the flywheel. Lock the flywheel and undo the bolts crosswise, one turn at a time, until the spring is without tension. Hold the clutch plate, so it does not fall.",
            "Judge the parts. Oil on the lining comes from a shaft seal, which has to be renewed now. Look at the flywheel for cracks, blue spots and grooves and check it with the straightedge. Turn the pilot bearing and the release bearing: roughness means renewal.",
            "Clean the flywheel and the new pressure plate with brake cleaner. Slide the clutch plate onto the gearbox shaft once to test it, and put a trace of high-temperature grease on the splines. Wipe off what is too much.",
            "Hold the clutch plate against the flywheel, with the side marked for the flywheel towards it. The longer hub mostly points to the gearbox. Centre it with the tool. Set the pressure plate on and tighten its bolts crosswise in several rounds to the torque. Then pull the centring tool out.",
            "Fit the new release bearing on its guide with a little grease, and check the fork and its pivot. It must slide freely.",
            "Lift the gearbox to exactly the same angle as the engine and push it on straight. Turn the shaft a little until the splines find each other. The bell housing must close by hand: never pull it on with the bolts. Then tighten them to the torque.",
            "Fit everything else in the opposite order with the marks in line, tighten to the torque, fill in gearbox oil, and adjust the free play of the pedal or bleed the hydraulic clutch.",
        ),
        checks = listOf(
            "All gears go in without grating with the engine running.",
            "The clutch takes hold evenly, without judder or slipping.",
            "No oil drips from the bell housing after a drive.",
            "Drive gently for the first days, so the lining beds in.",
        ),
        words = """clutch(?:es)?(?!\p{L})|embrayages?|embragues?|frizion[ei]|kupplung""",
        except = """cables?|câbles?|cavo|seil|pedal|pédale|fluid|liqui|líqui|flüssig|hydraul|master|slave|cylind|zylinder|cilind|fan |viscous""",
    )

    private val FUEL_PUMP = Procedure(
        key = "FUEL_PUMP",
        name = "Replace the fuel pump",
        settings = "fuel pump pressure nuts",
        safety = listOf(
            FIRE,
            "Cars with fuel injection hold pressure in the line, also with the engine off. Release it before you open anything, and wear safety glasses.",
        ),
        tools = listOf(
            "Open ring spanners for the unions and sockets",
            "Clamps or plugs for the hoses",
            "Tray that petrol does not attack",
            "Pressure gauge for fuel",
            "Torque wrench",
            "Cloths and a fire extinguisher",
        ),
        parts = listOf(
            "Fuel pump of the same type and pressure",
            "Gasket and insulating block for a mechanical pump",
            "New hose clips and hoses suited to today's petrol",
            "Fuel filter",
        ),
        stages = listOf(
            "Test first. Pull the hose off at the carburettor, lead it into a bottle, and turn the engine with the starter and the coil disconnected. Petrol has to come in strong, even spurts. With an electric pump, listen for it when the ignition is switched on, and check its fuse, relay and earth.",
            "Take the pressure off, open the tank cap for a moment and disconnect the earth cable of the battery. If the tank is higher than the pump, clamp the hose from the tank.",
            "Mark the inlet and the outlet. Put the tray underneath, undo the hoses or unions while holding the pump side with a second spanner, and close the ends.",
            "Mechanical pump: turn the engine by hand until its lever is without tension, undo both nuts evenly and take it off with its insulating block. Electric pump: undo the plug and the clamp, and note the direction of the arrow. A pump in the tank comes out through its cover with the ring undone.",
            "Clean the sealing face at the engine and stuff a cloth in the opening. Look at the lever and at the old gaskets: petrol in the engine oil comes from a torn diaphragm. In that case change the oil before you start.",
            "Compare the new pump with the old one: lever, thickness of the insulating block, connections, pressure. A block of another thickness changes the stroke of the pump.",
            "Fit the pump. Lay the lever on the right side of its cam, press the pump on by hand until it is flat, and tighten the nuts evenly to the torque. An electric pump has its arrow towards the engine and rubber under its clamp.",
            "Connect the hoses to the right sides with new clips behind the beads, and renew the filter. Connect the battery, fill the line with the hand lever or by switching the ignition on several times, and look for damp places before you start.",
        ),
        checks = listOf(
            "All connections are dry with the engine running, and again after a drive.",
            "The engine pulls evenly at full throttle.",
            "The pressure agrees with the manual.",
            "No oil leaks at the flange of the pump.",
        ),
        words = """(?:fuel|petrol|gasoline|gas)[ -]?(?:lift |feed )?pumps?|pompes? (?:à|a) (?:essence|carburant|gazole)|bombas? de(?: la)? (?:gasolina|combustible)|pomp[ae] (?:della |del |di )?(?:benzina|carburante)|(?:kraftstoff|benzin)pumpe""",
    )

    private val HEAD_GASKET = Procedure(
        key = "HEAD_GASKET",
        name = "Replace the cylinder head gasket",
        settings = "cylinder head bolts tightening order torque angle",
        safety = listOf(
            "Work on a completely cold engine. A warm head warps when its bolts are undone.",
            "Do this job only with the manual of this engine: the order of the bolts, the torque and the angles differ from engine to engine.",
            "The head is heavy. Lift it with a helper or a hoist.",
        ),
        tools = listOf(
            "Torque wrench and an angle gauge",
            "Sockets and keys that fit the head bolts exactly",
            "Straightedge and feeler gauges",
            "Plastic scraper and cleaner for gaskets",
            "Feeler gauges for the valve clearance",
            "Compression tester",
            "Boxes and labels for all small parts",
        ),
        parts = listOf(
            "Gasket set for the head of this engine",
            "New head bolts when the manual wants them",
            "Coolant, engine oil and filter",
            "Timing belt or chain parts if they are due",
        ),
        stages = listOf(
            "Be sure that it is the gasket: water in the oil, oil in the water, white smoke, bubbles in the radiator, or two neighbouring cylinders with low compression. Measure the compression of all cylinders and write it down.",
            "Disconnect the battery and drain the coolant at the radiator and the block. Take off the air cleaner, carburettor or injection parts, the exhaust pipe at the manifold, hoses and cables. Label everything and take photos.",
            "Turn the engine to top dead centre of cylinder one and mark the timing drive. Take off the rocker cover and undo the timing belt or chain as the manual says. Take out rockers and pushrods and keep them in their order.",
            "Loosen the head bolts in the order of the manual, mostly from the outside to the middle, a quarter of a turn at a time. Note where the longer ones sit. Lift the head off straight. If it sticks, tap it with wood and a mallet at a strong place, and never drive a screwdriver into the gap.",
            "Lay the head on wood, so no valve is bent. Look at the old gasket: a burnt track shows where it leaked. Look for cracks between the valves and round the plug threads.",
            "Clean both faces without scratching them, with cloths in the cylinders and channels. Blow the bolt holes dry: oil or water in a blind hole cracks the block. Lay the straightedge lengthwise, across and diagonally, and measure the gap with the feeler gauge. When it is above the limit of the manual, have the head skimmed.",
            "Lay the new gasket on dry, with the word TOP or OBEN upwards and all holes free. Use sealant only where the manual says so. Turn the pistons away from the top when the manual asks for it. Set the head down straight on its dowels.",
            "Oil the threads of the bolts and the faces under their heads lightly, or as the manual says. Tighten them in the order of the manual, from the middle to the outside, in all stages with the torque and the angle.",
            "Fit pushrods, rockers and the timing drive to the marks. Turn the engine two full turns by hand and check the marks again. Set the valve clearance. Fit all other parts with new gaskets.",
            "Change the oil and the filter, because water may have got in. Fill in coolant and bleed the system. Start the engine, watch the oil pressure, the temperature and leaks. Tighten the bolts again after the distance in the manual, if it asks for that.",
        ),
        checks = listOf(
            "The compression of all cylinders is close together.",
            "No bubbles in the coolant, no water in the oil, no white smoke when warm.",
            "The coolant level stays the same over several drives.",
            "The temperature stays normal.",
        ),
        words = """(?:cylinder )?head gaskets?|joints? de culasse|juntas? de(?: la)? culata|guarnizion[ei] (?:della |di )?testa(?:ta)?(?!\p{L})|(?:zylinder)?kopfdichtung""",
    )

    val all = listOf(BRAKE_DISCS, BRAKE_CYLINDERS, WATER_PUMP, THERMOSTAT, DAMPERS, ALTERNATOR, STARTER, CLUTCH_PLATE, FUEL_PUMP, HEAD_GASKET)
}
