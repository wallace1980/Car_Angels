package com.carangels.app.guide

import com.carangels.app.service.CarJob

/**
 * How a mechanic does one job on most cars. A small model knows little about cars, and it leaves steps out. So the app
 * brings the whole procedure, and the model only adds what the owner's manuals say about this car.
 *
 * The texts here are in English. `assets/procedures` holds the same texts in the other languages of the app, see
 * [Wording]. They hold no torque, clearance, pressure or quantity: those differ from car to car and only come from the
 * manual.
 *
 * @param key names it in the translations
 * @param settings words for what is tightened, filled or set, to find the pages with the values
 * @param stages in working order. Each one says how, not only what.
 * @param checks before the car goes back on the road
 */
class Procedure(
    val key: String,
    val name: String,
    val settings: String,
    val safety: List<String>,
    val tools: List<String>,
    val parts: List<String>,
    val stages: List<String>,
    val checks: List<String>,
    private val words: String = "",
    /** Words that show that another part is meant, such as the cable of the clutch. */
    except: String = "",
    /** It looks at the part and sets it, but does not say how to renew it. */
    val onlyChecks: Boolean = false,
) {
    private val pattern = if (words.isEmpty()) null else Regex("(?<!\\p{L})(?:$words)", RegexOption.IGNORE_CASE)

    private val exception = if (except.isEmpty()) null else Regex(except, RegexOption.IGNORE_CASE)

    /** It fits any part, so it does not name the bolts and hoses of this one. */
    val isGeneral get() = name.isEmpty()

    fun isNamedIn(text: String) = pattern?.containsMatchIn(text) == true && exception?.containsMatchIn(text) != true

    /** What it says, in English. */
    val wording get() = Wording(name, safety, tools, parts, stages, checks)
}

object Procedures {
    internal const val STANDS = "Never work under a car that is only held by a jack. Put it on axle stands at the jacking points of the manual, on firm level ground, with the other wheels chocked."
    internal const val FIRE = "Petrol vapour burns explosively. Work outside or with open doors, with a cold engine, without flames, sparks, cigarettes or lamps with a hot bulb, and with a fire extinguisher within reach."
    internal const val BRAKE = "Brakes keep you alive. If a step is not clear, or a part does not look as described, let a professional do or check the work."
    internal const val DUST = "Old brake linings can contain asbestos. Never blow the dust away or brush it dry. Wet it with brake cleaner, wipe it up and wear a mask."

    private val ENGINE_OIL = Procedure(
        key = "ENGINE_OIL",
        name = "Change the engine oil and the oil filter",
        settings = "sump drain plug oil filter capacity grade",
        safety = listOf(
            STANDS, "Drain the oil warm, not at full operating temperature: hot oil burns the skin.",
            "Used oil harms the skin and pollutes water. Wear gloves and take the oil and the old filter to a collection point.",
        ),
        tools = listOf(
            "Six-point socket or ring spanner that fits the drain plug without play. Some plugs need a hexagon or square key", "Oil filter wrench, strap or cup type",
            "Drain pan that holds more than the whole oil filling", "Funnel and measuring jug", "Torque wrench", "Lint-free cloths and gloves",
        ),
        parts = listOf("Engine oil of the grade in the manual", "Oil filter with its seals: a spin-on filter, or an element for a housing", "New sealing washer for the drain plug"),
        stages = listOf(
            "Warm the engine for about five minutes and switch it off. Take off the oil filler cap, so the oil runs out freely. Lift and secure the car so that it stands level.",
            "Find the drain plug at the lowest point of the oil sump. Do not mix it up with the plug of the gearbox or the axle: the sump is bolted to the bottom of the engine. Put the pan a little to one side, because the oil first shoots out in an arc.",
            "Loosen the plug anticlockwise with a tool that fits without play. Turn it out the last threads by hand while pressing it inwards, then pull it away quickly. Let the oil run out for at least ten minutes, until it only drips.",
            "Look at the old oil and the plug. Metal flakes point to worn bearings, a milky colour to water, a smell of petrol to a rich mixture. Clean the plug and the sealing face of the sump, put on a new washer, turn the plug in several threads by hand, then tighten it to the torque.",
            "Move the pan under the oil filter. A spin-on filter is loosened anticlockwise with the filter wrench. With an element in a housing, undo the centre bolt and take the housing off level, because it is full of oil. Make sure that the old rubber seal has come off as well: two seals on top of each other are pressed out and the engine loses its oil.",
            "Wipe the sealing face on the engine clean and wet the new seal with fresh oil. Turn a spin-on filter on by hand until the seal touches, then as far as printed on the filter, usually another three quarters of a turn, by hand only. For an element, renew the seals of the housing and of the centre bolt, seat the housing evenly in its groove and tighten the bolt to the torque.",
            "Fill in about three quarters of the quantity through the filler. Wait a few minutes, look at the dipstick, then add small amounts until the level is just below the upper mark. Close the cap.",
            "Start the engine and do not rev it. The oil lamp must go out or the pressure gauge rise within about ten seconds. If not, switch off at once and look for the reason. Let it idle for two minutes and look for leaks at the plug and the filter.",
            "Switch off, wait five minutes with the car on level ground, and read the dipstick again. The filter has taken up some oil, so top up to the upper mark, never above it.",
        ),
        checks = listOf("The plug and the filter are dry after a short drive.", "The level is between the marks, close to the upper one.", "The oil pressure comes up as usual.", "Date, odometer and oil grade are noted."),
    )

    private val AIR_FILTER = Procedure(
        key = "AIR_FILTER",
        name = "Replace the air filter",
        settings = "air cleaner element oil bath",
        safety = listOf("Work with the engine off and cold, and the ignition key out.", "Nothing may fall into the open intake. A nut or a washer in there destroys the engine."),
        tools = listOf("Screwdriver or a small spanner for the lid, often only clips or a wing nut", "Vacuum cleaner or a brush", "Clean lint-free cloth to cover the intake", "Lamp"),
        parts = listOf("Air filter element of the same type and height", "Seal for the lid if the old one is hard or torn", "Engine oil for the bowl, only for an oil-bath cleaner"),
        stages = listOf(
            "Find the air cleaner: a round pan on top of the carburettor, or a box at the side with a wide hose to the engine. Take a photo of the hoses, the clips and the position of the lid. Clean the outside, so that no dirt falls in when it is opened.",
            "Open the clips, the screws or the wing nut of the lid. Pull off hoses for the breather or for warm air only where they are in the way, and mark each one. Lift the lid straight up and keep the washers with it.",
            "Take the element out without tilting it, so the dirt stays on it. Cover the mouth of the carburettor or the intake with the clean cloth at once.",
            "Judge the old element. Hold a lamp behind a paper element: renew it when little light comes through, or when it is torn or wet with oil. Oil in it can come from a blocked crankcase breather. A foam element is washed, dried and lightly oiled. An oil-bath cleaner is emptied, its bowl and mesh washed and dried, and the bowl filled with engine oil up to its mark.",
            "Vacuum the housing and wipe the sealing edges. Look for cracks in the housing, the seal and the hoses: an engine that draws in dust there wears out fast.",
            "Compare the new element with the old one: the same height and diameter. Put it in the right way up, with its seal flat on the edge all the way round. Take the cloth out of the intake.",
            "Put the lid on with its mark or arrow in the old position. Close the clips one opposite the other, or turn the wing nut hand-tight. Push every hose back on its place.",
        ),
        checks = listOf("The cloth is out of the intake and no tool is left over.", "The lid cannot be turned by hand.", "The engine idles evenly, without a whistle from the air cleaner."),
    )

    private val FUEL_FILTER = Procedure(
        key = "FUEL_FILTER",
        name = "Replace the fuel filter",
        settings = "fuel filter union fuel pressure banjo bolt",
        safety = listOf(FIRE, "Cars with fuel injection hold pressure in the line, also with the engine off. Release it before you open anything, and wear safety glasses."),
        tools = listOf(
            "Two open ring spanners for the unions, one to hold and one to turn, or a screwdriver for hose clips", "Clamps for the hoses, or plugs to close them", "Tray that petrol does not attack", "Cloths and safety glasses", "Fire extinguisher",
        ),
        parts = listOf("Fuel filter of the same type and size", "New hose clips of the kind for fuel hoses", "New sealing rings when the filter has banjo unions", "Fuel hose suited to today's petrol if the old one is hard or cracked"),
        stages = listOf(
            "Find the filter. With a carburettor it sits in the hose between the fuel pump and the carburettor, in the glass bowl of the pump or behind the inlet union of the carburettor. With injection it is a metal can near the tank or in the engine bay. Note the arrow on it: it shows the way of the fuel, towards the engine.",
            "Take the pressure off. With injection, pull the fuse or the relay of the fuel pump and let the engine run until it stops. With a carburettor, open the tank cap for a moment. Then disconnect the earth cable of the battery.",
            "Put the tray under the filter and a cloth round the connection. Clamp the hoses on both sides without crushing them, or have the plugs ready.",
            "Undo the clips or the unions. Hold the filter with the second spanner, so the pipe does not twist. Pull a stuck hose off with a turning movement, not with a sharp tool. Let the fuel run into the tray and close the ends.",
            "Empty the old filter against the flow into a glass jar. Rust or dirt means that the tank needs cleaning. Bend the hose ends: cut off or renew a hose that shows cracks.",
            "Fit the new filter with its arrow towards the engine. Push the hoses fully over the beads, set the new clips behind the beads and tighten them until the rubber just begins to bulge. At banjo unions put a new sealing ring on each side and tighten to the torque while holding the filter.",
            "With a glass bowl, take the bowl off, wash the strainer and the bowl in clean petrol, renew the gasket and tighten the clamp by hand.",
            "Take the clamps off, wipe up every drop and let the vapour go. Connect the battery and the pump. Switch the ignition on a few times, or work the hand lever of the pump, so the line fills. Look at both connections with a dry cloth before you start the engine.",
        ),
        checks = listOf("Both connections stay dry with the engine running, and again after a short drive.", "The hose touches neither the exhaust nor moving parts.", "Cloths with petrol dry outside, never in a bin indoors."),
    )

    private val SPARK_PLUGS = Procedure(
        key = "SPARK_PLUGS",
        name = "Replace the spark plugs",
        settings = "spark plug torque electrode gap type",
        safety = listOf("Let the engine cool down. The threads of a hot aluminium head are easily torn out.", "Switch the ignition off and take the key out. Electronic ignitions give dangerous voltages."),
        tools = listOf(
            "Spark plug socket with a rubber insert, on older engines mostly for a 21 mm hexagon, on later ones often 16 mm", "Ratchet with an extension, and a joint for hidden plugs", "Wire gauge for the electrode gap", "Torque wrench", "Brush or compressed air", "Tape and a pen for the leads",
        ),
        parts = listOf("A set of spark plugs of the type and heat range in the manual"),
        stages = listOf(
            "Mark each plug lead with the number of its cylinder and take a photo. A mixed-up lead changes the firing order.",
            "Pull off each connector with a turning movement at its boot, never at the cable. Look at the boots: cracks, green copper or burnt marks mean a new lead.",
            "Brush or blow the dirt out of the recesses before you loosen a plug. Otherwise it falls into the cylinder.",
            "Put the socket on straight and loosen the plug anticlockwise. If it binds, turn it back a little, put a drop of penetrating oil on the thread and work it to and fro. Lay the plugs down in the order of the cylinders.",
            "Read the old plugs. Light brown to grey is healthy. Black and dry means too much fuel, black and wet means oil, white or blistered means too hot or too little fuel. One plug that differs from the others shows a cylinder with a problem.",
            "Compare the new plugs with the manual: type, heat range, length of the thread. Check the gap of each with the wire gauge, and correct it by bending only the side electrode.",
            "Turn each plug in with the socket and the extension by hand, without the ratchet, for several turns. When it does not turn easily, take it out and start again: a crossed thread ruins the head. Then tighten it to the torque. Without a torque wrench: a new plug with a flat ring a quarter to half a turn after it touches, a plug with a tapered seat only a sixteenth of a turn.",
            "Push the connectors on until they click or sit firmly, each on its cylinder. Lay the leads away from the exhaust.",
        ),
        checks = listOf("The engine starts at once and idles evenly on all cylinders.", "It pulls without misfiring when you accelerate.", "The type of plug and the odometer are noted."),
    )

    private val COOLANT = Procedure(
        key = "COOLANT",
        name = "Change the coolant",
        settings = "cooling system capacity antifreeze radiator drain plug thermostat",
        safety = listOf(
            "Never open the radiator or the expansion tank while the engine is hot. Steam and boiling water shoot out.", "Coolant is poisonous and tastes sweet. Keep people and animals away from it and wipe up every drop.",
            "An electric fan can start by itself, also with the ignition off. Disconnect it when your hands are near it.",
        ),
        tools = listOf("Drain pan that holds the whole filling", "Screwdriver or pliers for the hose clips", "Spanner for the drain plug of the engine block", "Funnel and garden hose", "Antifreeze tester"),
        parts = listOf("Antifreeze of the type in the manual", "Distilled water", "Hose clips, and hoses that are soft, cracked or swollen", "Sealing washer for the drain plug of the block"),
        stages = listOf(
            "With a cold engine, set the heater to hot, so its circuit drains too. Put a cloth over the cap and open it in two stages.",
            "Put the pan under the radiator. Open the drain tap, or undo the lower radiator hose at its lowest end. Then open the drain plug on the side of the engine block, if there is one: up to a third of the filling stays in there. Open the bleed screws at the highest points.",
            "Flush with clean water from above until it runs out clear. When there is a lot of rust or sludge, flush the radiator and the block separately and against the normal direction.",
            "Squeeze every hose: soft, hard or cracked ones are renewed now. Look at the seal of the cap, the clips, the water pump for drips at its shaft, and the thermostat housing.",
            "Close the drain tap, the block plug with a new washer, and the lower hose. Set the clip behind the bead of the pipe.",
            "Mix antifreeze and distilled water. Half and half suits most climates. Older engines with brass radiators usually need the classic type with silicate. Do not mix it with modern long-life types: they can form sludge.",
            "Fill slowly, with the bleed screws open, until coolant without bubbles comes out. Close the screws from the lowest to the highest and fill up to the mark.",
            "Run the engine at a fast idle with the cap loose. When the thermostat opens, the upper hose gets hot and the level drops. Squeeze the hose a few times to move the air on, top up and close the cap.",
        ),
        checks = listOf("The temperature stays normal on a test drive, and the heater blows hot.", "All hoses, the tap and the plug are dry.", "The level is right again when the engine has cooled down completely.", "The old coolant goes to a collection point, never into the drain."),
    )

    private val BRAKE_FLUID = Procedure(
        key = "BRAKE_FLUID",
        name = "Change the brake fluid and bleed the brakes",
        settings = "bleed nipple screw brake fluid DOT wheel order",
        safety = listOf(
            BRAKE, "Brake fluid takes off paint and burns the eyes. Cover the wing, wear glasses and gloves, and rinse spilled fluid with plenty of water.", STANDS,
            "Only use fluid from a sealed container, of the type on the reservoir cap. Never mix silicone fluid with the others.",
        ),
        tools = listOf("Ring spanner for the bleed nipples, mostly 7 to 11 mm", "Clear hose that fits the nipple tightly", "Bottle with some fresh fluid in it", "Syringe or suction bottle for the reservoir", "A helper for the pedal, or a pressure bleeder", "Block of wood for under the pedal"),
        parts = listOf("Brake fluid of the type on the reservoir cap", "Rubber caps for the nipples"),
        stages = listOf(
            "Clean the reservoir and its cap before you open it. Draw out the old fluid with the syringe, but leave the outlets covered, and fill up with fresh fluid to the upper mark.",
            "Put the car on stands and take the wheels off where the nipples cannot be reached. Lay a block of wood under the pedal: in an old master cylinder the seals tear when they slide over the rust at the end of the bore.",
            "Start at the wheel with the longest pipe from the master cylinder and end at the one with the shortest, unless the manual gives another order.",
            "Clean the nipple and take off its cap. Put a little penetrating oil on it and wait. Put on the ring spanner first, then the hose, and hold the end of the hose under the fluid in the bottle, higher than the nipple.",
            "Your helper presses the pedal slowly and holds it down. Open the nipple half a turn: old fluid and bubbles run through the hose. Close it before the pedal comes back up, or it draws air in. Say the commands aloud. Repeat until the fluid is clear and without bubbles.",
            "After every five strokes, top up the reservoir. If it runs empty, air gets into the master cylinder and you start again from the first wheel.",
            "Close the nipple to the torque. It is hollow and breaks easily, so do not force it. Wipe it dry and put the cap on. Go on with the next wheel.",
            "If the clutch is hydraulic, bleed it in the same way at its slave cylinder. It often shares the reservoir.",
            "Fill the reservoir to the upper mark, clean the vent hole in the cap and close it. Rinse all wet parts with water.",
        ),
        checks = listOf(
            "The pedal is firm and high, and does not sink while you press it hard for a minute.", "Every nipple and pipe is dry.", "Test the brakes at walking pace first, then on an empty road.", "The old fluid goes to a collection point.",
        ),
    )

    private val GEARBOX_OIL = Procedure(
        key = "GEARBOX_OIL",
        name = "Change the gearbox oil",
        settings = "gearbox transmission drain plug filler plug oil capacity grade",
        safety = listOf(STANDS, "Warm oil burns. Wear gloves, and take the old oil to a collection point."),
        tools = listOf("Key or socket for the filler and drain plugs, often a square or a hexagon key", "Drain pan", "Filling pump or a syringe with a hose", "Torque wrench", "Wire brush"),
        parts = listOf("Gearbox oil of exactly the grade in the manual", "New sealing washers for both plugs", "For an automatic gearbox: filter and pan gasket"),
        stages = listOf(
            "Drive a few kilometres, so the oil is warm and carries the dirt out with it. Then lift the car so that it stands level.",
            "Find both plugs on the gearbox: the filler plug half way up the side, the drain plug at the bottom. Clean round them with the wire brush.",
            "Open the filler plug first. If it cannot be loosened, stop here: a drained gearbox that cannot be filled again does not drive.",
            "Put the pan underneath and open the drain plug. Let the oil run out for at least fifteen minutes.",
            "Look at the oil and at the magnet of the plug. Fine grey paste is normal wear. Chips or pieces of brass mean damage to teeth or synchroniser rings. Clean the plug.",
            "Put on a new washer, turn the drain plug in by hand and tighten it to the torque.",
            "Fill through the upper hole with the pump until the oil just runs out of it, or fill in the quantity of the manual. Wait until it stops dripping. Many old gearboxes with brass rings need a mild GL-4 oil: a GL-5 oil can attack them, so follow the manual exactly.",
            "Close the filler plug with a new washer and tighten it to the torque. With an automatic gearbox, renew the filter and the gasket of the pan as well, and read the level as the manual says, mostly with the engine running.",
        ),
        checks = listOf("Every gear goes in easily, warm and cold.", "Both plugs are dry after a drive.", "The grade of the oil and the odometer are noted."),
    )

    private val AXLE_OIL = Procedure(
        key = "AXLE_OIL",
        name = "Change the oil of the rear axle",
        settings = "rear axle differential final drive plug oil capacity hypoid",
        safety = listOf(STANDS, "Hypoid oil smells strongly and irritates the skin. Wear gloves, and take the old oil to a collection point."),
        tools = listOf("Key or socket for the plugs, often a square or a hexagon key", "Drain pan", "Filling pump or a syringe with a hose", "Torque wrench", "Suction pump when there is no drain plug"),
        parts = listOf("Hypoid oil of the grade in the manual, with the additive for a limited-slip differential if the car has one", "New sealing washers"),
        stages = listOf(
            "Drive a few kilometres to warm the oil. Lift the car so that it stands level, not only at the back, or the level will be wrong.",
            "Clean round the filler plug on the side or the rear of the axle housing, and open it first. If it does not come loose, stop here.",
            "Open the drain plug at the bottom and let the oil run out for fifteen minutes. Without a drain plug, draw the oil out through the filler hole, or undo the lower screws of the cover.",
            "Look at the magnet and the oil. Fine paste is normal, chips mean damage to the gears or the bearings. Milky oil means that water came in.",
            "Clean the breather on top of the housing. A blocked breather presses the oil out through the shaft seals and onto the brakes.",
            "Tighten the drain plug with a new washer to the torque. Fill slowly up to the lower edge of the filler hole and wait until no more oil runs out. Close the filler plug to the torque.",
        ),
        checks = listOf("No oil at the plugs, the cover, and the inside of the rear wheels after a drive.", "The axle does not howl when you accelerate or lift off."),
    )

    private val TIMING_BELT = Procedure(
        key = "TIMING_BELT",
        name = "Replace the timing belt",
        settings = "timing belt tensioner crankshaft pulley bolt camshaft timing marks",
        safety = listOf(
            "In many engines the valves hit the pistons when the belt is one or two teeth out. Do this job only with the manual of this engine and its locking tools. Otherwise give it to a specialist.",
            "Work on a cold engine with the battery disconnected.", "Never turn the engine by the camshaft, and never against its running direction.",
        ),
        tools = listOf("Locking tools for the camshaft and the crankshaft of this engine", "Tool for the tensioner", "Large socket and a long bar for the crankshaft bolt", "Torque wrench and an angle gauge", "Paint pen"),
        parts = listOf("Timing belt", "Tensioner and guide pulleys", "Water pump, if the belt drives it", "Shaft seals that leak", "Crankshaft pulley bolt when the manual wants a new one"),
        stages = listOf(
            "Disconnect the battery. Take out the spark plugs, so the engine turns easily by hand. Remove the drive belts, the pulleys and the covers in front of the timing belt. If an engine mount is in the way, support the engine with a jack and a block of wood first.",
            "Turn the engine at the crankshaft bolt in its running direction until cylinder one is at top dead centre and all marks on the crankshaft and camshaft wheels line up. Take a photo and add your own paint marks on the belt and the wheels.",
            "Lock the camshaft and the crankshaft with the special tools. Loosen the tensioner and take the belt off. From now on, turn neither shaft.",
            "Turn every pulley by hand: roughness, noise or play means renewal. Look for oil at the shaft seals and for coolant at the water pump. Oil destroys the new belt, so renew what leaks. It is usual to renew the tensioner, the pulleys and the pump with the belt.",
            "Put the new belt on in its running direction and never bend it sharply. Begin at the crankshaft and keep the side without the tensioner tight, so the slack is only at the tensioner.",
            "Tension the belt exactly as the manual says and tighten the tensioner to the torque. Remove all locking tools.",
            "Turn the engine two full turns by hand at the crankshaft. When you feel resistance, stop: a valve touches a piston. All marks must line up again. Check the tension once more and correct it.",
            "Fit the covers, the pulleys, the engine mount and the drive belts, and tighten every bolt to its torque. Fit the spark plugs and connect the battery.",
        ),
        checks = listOf("The engine turned two full turns by hand without resistance, and the marks line up.", "It starts at once and runs evenly, without a whine or a slapping sound.", "Date and odometer are noted on a sticker in the engine bay."),
    )

    private val VALVES = Procedure(
        key = "VALVES",
        name = "Check and adjust the valve clearance",
        settings = "valve clearance inlet exhaust rocker cover nut firing order",
        safety = listOf("Switch the ignition off and take the key out before you turn the engine by hand.", "Measure at the temperature the manual gives, cold or hot. The value is wrong at the other one."),
        tools = listOf("Feeler gauges", "Ring spanner for the lock nut and a screwdriver or key for the adjusting screw", "Socket for the crankshaft bolt", "Spark plug socket", "Torque wrench"),
        parts = listOf("Gasket for the rocker cover", "Seals or washers for its nuts", "Adjusting shims when the engine has no screws"),
        stages = listOf(
            "Let the engine reach the temperature the manual asks for, mostly quite cold. Take out the spark plugs, so it turns easily by hand.",
            "Disconnect the breather and whatever lies over the rocker cover. Undo its nuts evenly from the outside to the middle and lift it off. If it sticks, tap it with a rubber mallet. Do not lever at the sealing face.",
            "Turn the engine in its running direction until cylinder one is at top dead centre of the compression stroke: both of its rockers have play. At that moment the valves of its partner cylinder are changing over.",
            "Push the feeler gauge of the right thickness between the rocker or cam and the valve stem. Inlet and exhaust often have different values: the exhaust valve sits on the side of the exhaust manifold. The gauge must slide with a light, even drag. One size larger must not go in.",
            "To adjust, hold the screw and loosen the lock nut. Turn the screw until the gauge drags lightly. Hold the screw still while you tighten the nut to the torque, then measure again: the nut nearly always changes the setting a little.",
            "Go on with the next cylinder in the firing order. Turn the engine half a turn for each step with four cylinders, a third of a turn with six. Write down every value.",
            "Clean both sealing faces, fit a new gasket without twisting it, set the cover on and tighten its nuts evenly from the middle to the outside. Too much force bends the cover and it leaks.",
        ),
        checks = listOf("Every value is written down and within the range of the manual.", "The engine runs with a light, even ticking. Silence at one valve can mean that it does not close.", "The cover stays dry after a drive."),
    )

    private val IGNITION = Procedure(
        key = "IGNITION",
        name = "Renew the contact points and set the ignition timing",
        settings = "contact breaker points gap dwell ignition timing degrees distributor",
        safety = listOf("Switch the ignition off before you touch the distributor. With the key on, the coil gets hot and gives shocks.", "Keep hair, sleeves and cables away from the fan and the belts when the engine runs."),
        tools = listOf("Feeler gauges", "Small screwdrivers", "Socket for the crankshaft bolt", "Timing light, or a test lamp", "Dwell meter if you have one", "Spanner for the clamp bolt of the distributor"),
        parts = listOf("Contact breaker points", "Condenser", "Rotor arm and distributor cap when they are burnt or cracked", "A little high-melting-point grease"),
        stages = listOf(
            "Mark the plug leads on the cap and unclip it. Look inside: fine black lines are cracks that lead the current away. Burnt contacts mean a new cap. Pull the rotor straight up.",
            "Take a photo of the wires at the points. Undo the screw of the contact set and the wire, and note the order of the insulating washers. One washer in the wrong place, and there is no spark. Do not drop a screw into the distributor.",
            "Wipe the cam clean and give it a thin film of grease, and put a drop of oil on the felt or the shaft. Fit the new points and the condenser with the wires as before. Wipe the contacts free of oil with clean paper.",
            "Turn the engine by hand until the heel of the points stands on the highest point of a cam. Measure the gap with the feeler gauge, move the fixed contact until the gauge drags lightly, tighten the screw and measure again. With a dwell meter, check the angle with the engine running.",
            "Always set the gap before the timing, because the gap changes the timing. Fit the rotor and the cap until they click in.",
            "Find the timing marks on the crankshaft pulley or the flywheel and mark them with chalk. For the static method, turn the engine to the mark and connect the test lamp between the terminal of the points and earth.",
            "Loosen the clamp of the distributor just enough to turn it by hand. Static: turn the distributor until the lamp just lights. With the timing light: warm engine at idle, vacuum hose off and closed when the manual says so, then turn the distributor slowly until the marks stand still at the right value.",
            "Tighten the clamp and look at the marks once more. Raise the speed: the mark must wander evenly towards early, which shows that the advance works.",
        ),
        checks = listOf("The engine starts at once, idles evenly and pulls without pinking.", "The marks still agree after the clamp is tight.", "Gap and timing are noted."),
    )

    private val DRIVE_BELTS = Procedure(
        key = "DRIVE_BELTS",
        name = "Check, adjust or replace the drive belts",
        settings = "fan belt tension deflection alternator adjusting bolt",
        safety = listOf("Take the ignition key out before your hands go near the belts. An electric fan can start by itself.", "Never touch a belt while the engine runs."),
        tools = listOf("Spanners for the pivot bolt and the adjusting bolt of the alternator", "Bar of wood or a padded lever", "Ruler", "Lamp"),
        parts = listOf("Drive belt of the same width and length"),
        stages = listOf(
            "Turn the belt over with your fingers and look at its sides and its inside with a lamp. Cracks, frayed edges, missing ribs, oil or glassy sides mean a new belt.",
            "Lay the ruler across the longest free run and press in the middle with a firm thumb. Compare how far the belt gives way with the value of the manual. Too loose squeals and charges badly, too tight wears out the bearings of the alternator and the water pump.",
            "To loosen it, first undo the pivot bolt a little and then the bolt in the slotted bracket. Swing the alternator towards the engine.",
            "Take the belt off by hand. Some have to be threaded over the fan blades. Never lever it over the edge of a pulley: that breaks the cords inside. Turn the pulleys by hand and feel for roughness and play. Clean oil and rust out of the grooves.",
            "Compare the new belt with the old one and lay it in all grooves. It has to touch the sides of the groove, not the bottom.",
            "Pull the alternator outwards, with the lever only against its strong front housing, until the tension is right. Tighten the bolt in the bracket first, then the pivot bolt, to the torque. Press on the belt again.",
            "Let the engine run for a few minutes and check the tension once more. A new belt stretches, so repeat this after the first drives.",
        ),
        checks = listOf("The belt runs straight and quietly, also with the lights and the blower on.", "The charge lamp goes out.", "The temperature stays normal."),
    )

    private val BRAKES = Procedure(
        key = "BRAKES",
        name = "Inspect the brakes",
        settings = "brake pad lining minimum thickness disc drum wheel nuts",
        safety = listOf(BRAKE, DUST, STANDS),
        tools = listOf("Wheel brace and a torque wrench", "Vernier caliper or a depth gauge", "Lamp and a mirror", "Brake cleaner and cloths", "Tool for the adjuster of drum brakes"),
        parts = listOf("Brake pads or shoes when they are worn, always for both wheels of an axle", "Brake fluid", "Split pins and clips"),
        stages = listOf(
            "Press the pedal hard with the engine off and hold it for a minute. It must be firm and must not sink. Look at the level of the fluid: a low level means worn pads or a leak.",
            "Loosen the wheel nuts a little while the car stands on its wheels. Then lift and secure it and take the wheels off, one axle after the other.",
            "Disc brakes: look through the opening of the caliper and measure the lining of both pads at the thinnest place. Compare it with the minimum of the manual. A difference between the inner and the outer pad means a piston or a slide that sticks.",
            "Measure the thickness of the disc at several places, not at the worn edge. Feel for grooves and look for cracks, blue spots and rust. Turn the wheel hub: the disc must not wobble.",
            "Drum brakes: release the hand brake, slacken the adjuster and pull the drum off. Measure the linings. Lift the rubber caps of the wheel cylinder: a wet inside means a new cylinder. Oil on the linings comes from the axle seal.",
            "Bend every brake hose between your fingers and look for cracks, bulges and wet places. Follow the metal pipes along their whole length and scrape off the dirt where they are rusty.",
            "Adjust the drum brakes: turn the adjuster until the wheel locks, then back until it turns freely with a light rubbing sound at most. Do the same with every shoe that has its own adjuster.",
            "Fit the wheels, turn the nuts on by hand, lower the car and tighten them crosswise to the torque. Pump the pedal until it is firm before you drive.",
        ),
        checks = listOf("The pedal is firm and at its usual height.", "All wheels turn freely with the brake off.", "The car brakes straight at walking pace, then on an empty road.", "The measured values are written down for the next time."),
        onlyChecks = true,
    )

    private val BRAKE_PADS = Procedure(
        key = "BRAKE_PADS",
        name = "Replace the brake pads",
        settings = "brake caliper bolt pad retaining pin disc minimum thickness wheel nuts",
        safety = listOf(BRAKE, DUST, STANDS, "Always renew the pads of both wheels of an axle. Do one side at a time, so the other shows how it goes together."),
        tools = listOf("Wheel brace and a torque wrench", "Pin punch and a small hammer, or spanners for the slide bolts", "Piston spreader, or a clamp with a flat piece of wood", "Wire or a hook to hang up the caliper", "Wire brush, brake cleaner and cloths", "Syringe for the reservoir"),
        parts = listOf("Set of brake pads for one axle", "New pins, springs, shims and split pins", "Grease for brake parts that stands heat"),
        stages = listOf(
            "Loosen the wheel nuts a little on the ground, lift and secure the car and take the wheel off. Turn the steering outwards to reach the front caliper better.",
            "Take a photo of the pads, the springs and the shims. Draw some fluid out of the reservoir with the syringe, because it rises when the pistons go back.",
            "Fixed caliper: pull the split pins or clips, drive the retaining pins out with the punch and hold the spring with a finger. Sliding caliper: undo one slide bolt and swing the caliper up, or both and take it off. Never let it hang by its hose. Tie it up with the wire.",
            "Pull the old pads out, inner and outer, and note which is which and where the shims sit. Measure the linings and compare both sides.",
            "Clean the guides with the wire brush and brake cleaner until bare metal shows. Look at the dust caps of the pistons: torn or wet ones mean that the caliper has to be overhauled. Measure the disc and compare it with the minimum.",
            "Press each piston back slowly and straight, with an old pad or the wood between. Watch the opposite piston, so it does not come out, and the level in the reservoir.",
            "Put a very thin film of brake grease on the edges and the back of the metal plates only. Slide the new pads in: they must move easily in the guides. Fit the shims in the right direction, the springs, the new pins and split pins.",
            "Swing the caliper back, with the slides cleaned and greased, and tighten the bolts to the torque. The hose must not be twisted.",
            "Press the pedal several times with short strokes until it is firm. Only then has the pad reached the disc. Fill the reservoir to the upper mark. Do the other side in the same way.",
            "Fit the wheels and tighten the nuts crosswise to the torque with the car on the ground.",
        ),
        checks = listOf("The pedal is firm before the car moves.", "The wheel turns freely with a light rubbing at most.", "Bed the pads in: some gentle stops with pauses for cooling, no hard braking at first.", "Check the wheel nuts and the level of the fluid again after the first drive."),
        words = """(?:brake )?pads?(?!\p{L})|plaquettes?|pastillas?|pastiglie|bremsbel[aä]g|bremsklötze""",
    )

    private val BRAKE_SHOES = Procedure(
        key = "BRAKE_SHOES",
        name = "Replace the brake shoes of a drum brake",
        settings = "brake drum shoe lining diameter adjuster wheel nuts hub nut",
        safety = listOf(BRAKE, DUST, STANDS, "The springs are under strong tension. Wear safety glasses.", "Work on one side at a time, so the other shows how the springs sit."),
        tools = listOf("Wheel brace and a torque wrench", "Brake spring pliers", "Spanner or tool for the adjuster", "Rubber band or a clip for the wheel cylinder", "Puller for a drum that sticks", "Brake cleaner and cloths"),
        parts = listOf("Set of brake shoes for one axle", "Set of return springs and hold-down clips", "Wheel cylinders if they are wet inside", "Grease for brake parts that stands heat"),
        stages = listOf(
            "Loosen the wheel nuts, lift and secure the car, release the hand brake and take the wheel off. Slacken the adjuster completely.",
            "Pull the drum off straight. If it sticks, tap it round the hub with a rubber mallet, or press it off with two screws when it has threads for them. A ridge at the edge has to be freed with the adjuster.",
            "Take a photo of both sides: where each spring hooks in, which end is longer, and which shoe has the longer lining.",
            "Unhook the return springs with the pliers, press the hold-down clips in and turn them. Take the shoes off the wheel cylinder and unhook the cable of the hand brake. Put the rubber band round the cylinder, so the pistons stay in.",
            "Clean the backplate and the adjuster. Lift the caps of the wheel cylinder: any fluid there means a new cylinder. Look at the drum for grooves and cracks and measure its diameter. Do not press the pedal now.",
            "Put a thin film of brake grease on the places where the shoes slide on the backplate and on the thread of the adjuster. Nothing may get on the lining: touch it only with clean hands.",
            "Hook the hand brake cable and the springs in on the bench or on the car as in your photo. Set the shoes into the wheel cylinder and the lower support, and fit the hold-down clips. Compare with the other side.",
            "Fit the drum, press the pedal a few times to centre the shoes, and turn the adjuster until the wheel locks. Turn it back until the wheel is just free. Do the other side in the same way and then adjust the hand brake.",
            "Fit the wheels and tighten the nuts crosswise to the torque with the car on the ground.",
        ),
        checks = listOf("The pedal is firm and high. A long way means that the shoes are not adjusted.", "The wheel turns freely after braking.", "The hand brake holds on a slope.", "Test at walking pace first, and adjust again after some days of driving."),
        words = """brake shoes?|brake linings?|drum brakes?|mâchoires?|garnitures? de frein|zapatas?|ganasce|bremsbacken|trommelbremse""",
    )

    private val TYRES = Procedure(
        key = "TYRES",
        name = "Check the tyres and the wheels",
        settings = "tyre pressure front rear wheel nuts torque",
        safety = listOf("Measure the pressure on cold tyres. Never let air out of a warm tyre.", STANDS, "Old tyres can burst although they have deep tread. Rubber gets hard after some years, whatever the distance."),
        tools = listOf("Pressure gauge", "Tread depth gauge", "Torque wrench", "Jack and axle stands", "Lamp"),
        parts = listOf("Valve caps", "Tyres of the size and speed rating in the papers, two on an axle"),
        stages = listOf(
            "Measure the pressure of all wheels and the spare wheel in the morning, before driving. Compare with the values for front and rear in the manual and correct them.",
            "Measure the depth of the tread at the inside, the middle and the outside. Wear in the middle means too much pressure, at both edges too little, on one side a wrong wheel alignment, in patches a tired damper.",
            "Read the age on the side wall: the last four digits after DOT are the week and the year. Three digits mean a tyre from before the year 2000, which has to go.",
            "Look at both side walls, also the inner one, for cracks, bulges and cuts. Pull stones out of the tread.",
            "Lift one wheel after the other and turn it. Watch the rim against a fixed point: a wobble means a bent rim or a damaged tyre. Shake it at the top and the bottom to feel the bearing.",
            "When you change a wheel: loosen the nuts on the ground, lift the car, take the wheel off, clean the seat on the hub, turn all nuts on by hand with the cone towards the rim, lower the car and tighten crosswise to the torque.",
        ),
        checks = listOf("All pressures agree with the manual, also in the spare wheel.", "The wheel nuts are tightened again after the first short drive.", "The car runs straight and without shaking."),
        words = """change (?:a |the )?wheels?|wheel nuts|changer (?:une |la )?roue|cambiar (?:una |la )?rueda|cambiare (?:una |la )?ruota|radwechsel|rad wechseln""",
    )

    private val CHASSIS_GREASE = Procedure(
        key = "CHASSIS_GREASE",
        name = "Grease the chassis and the steering",
        settings = "lubrication chart grease nipples points",
        safety = listOf(STANDS, "Keep grease away from brake linings, discs and tyres."),
        tools = listOf("Grease gun with a coupling that fits the nipples", "Wire brush and cloths", "Oil can", "Lamp and the lubrication chart of the manual"),
        parts = listOf("Chassis grease of the type in the manual", "New grease nipples for blocked ones"),
        stages = listOf(
            "Take the lubrication chart of the manual and mark every point. Usual places: king pins or ball joints, track rod ends, steering idler, propeller shaft joints and its sliding piece, hand brake linkage, pedal shafts. Count them, so none is forgotten.",
            "Lift the car so that the front wheels hang free. Then the grease reaches the loaded side of the joints as well.",
            "Wipe each nipple clean before you put the gun on. Dirt on it goes straight into the bearing.",
            "Press the coupling on straight and pump slowly until clean grease comes out at the edge of the joint. At joints with a rubber boot stop when the boot begins to swell, or it bursts.",
            "If no grease goes in, take the nipple out, clean the hole and fit a new one. Turn the steering to both sides, or move the joint, and pump again.",
            "Wipe off all grease that came out: it holds sand and water. Put a few drops of oil on the hinges, the locks and the linkages of the throttle and the hand brake.",
        ),
        checks = listOf("The number of greased points agrees with the chart.", "The steering turns easily from stop to stop.", "No grease is on the brakes or the tyres."),
    )

    private val BATTERY = Procedure(
        key = "BATTERY",
        name = "Check and care for the battery",
        settings = "battery voltage terminal earth charging",
        safety = listOf("A battery gives off gas that explodes. No flames or sparks near it, also not while it charges.", "The acid burns skin, eyes and clothes. Wear glasses and gloves.", "Take the earth cable off first and put it on last. Look in the manual which pole is earth: many old British cars have positive earth."),
        tools = listOf("Spanner for the terminals", "Battery brush or fine sandpaper", "Voltmeter", "Hydrometer for a battery with caps", "Charger that suits the battery"),
        parts = listOf("Distilled water", "Terminal grease"),
        stages = listOf(
            "Let the car stand for some hours, then measure the voltage between the poles with everything switched off. A charged battery of twelve volts shows a little above twelve and a half.",
            "Switch everything off and undo the terminal of the earth cable first, then the other one. Lift them off with a turning movement. Do not hit them.",
            "Clean the poles and the inside of the terminals until they shine. Rinse white or green crust off with warm water and baking soda, but let none get into the cells.",
            "With removable caps, look into each cell: the plates have to be covered. Top up with distilled water only, up to the mark. Compare the density of the cells: one that differs clearly means a dying battery.",
            "Look at the tray for rust, at the hold-down clamp, and at the earth strap between the body and the engine. A loose battery or a corroded strap causes many electrical faults.",
            "Fit the live terminal first and the earth last, tighten them so they cannot be turned by hand, and cover them with terminal grease.",
            "Start the engine and measure again at a fast idle. The voltage has to rise clearly. If not, look at the belt, the alternator or dynamo, and the regulator.",
        ),
        checks = listOf("Clock, radio code and lights work again.", "The charge lamp goes out above idle.", "The battery cannot move in its tray."),
    )

    private val CARBURETTOR = Procedure(
        key = "CARBURETTOR",
        name = "Clean and adjust the carburettor",
        settings = "carburettor idle speed mixture screw float level jet",
        safety = listOf(FIRE, "Exhaust gas kills. Adjust the engine outside, never in a closed garage."),
        tools = listOf("Screwdrivers that fit the jets exactly", "Small spanners", "Carburettor cleaner and compressed air", "Rev counter", "Vacuum or air flow meter for several carburettors", "Tray with compartments"),
        parts = listOf("Gasket set for this type of carburettor", "Float needle valve", "Seal for the flange"),
        stages = listOf(
            "Before you touch the carburettor, check the ignition, the plugs, the valve clearance and the air filter. Most carburettor faults come from there. Spray a little cleaner round the flange with the engine idling: when the speed changes, it draws in false air.",
            "Read the type number on the housing or its tag. Take photos of the linkage and the hoses, close the fuel line and take off the air cleaner.",
            "Take the lid of the float chamber off. Note the way of the float and its pin. Look for water, rust and sludge at the bottom. Shake the float: a splash means a hole.",
            "Turn the mixture screw in gently until it touches and count the turns, then take it out. Unscrew the jets with a screwdriver that fits, and write down the number and the place of each.",
            "Spray all passages with cleaner and blow them through. Never push wire through a jet: a scratch changes its size. Look at the tip of the mixture screw for a groove.",
            "Put everything together with new gaskets. Turn the mixture screw in until it touches lightly and back by the number of turns you counted. Set the float level to the value of the manual.",
            "Warm the engine up fully, with the choke open. Set the idle speed with the stop screw of the throttle. Turn the mixture screw slowly to the point where the engine runs fastest and smoothest, then set the idle speed again. Repeat both once.",
            "With several carburettors, first bring them into step with the flow meter at the linkage, then set the mixture of each by the same amount.",
        ),
        checks = listOf("The engine idles evenly when warm and takes the throttle without a hole.", "No fuel leaks at the lid, the unions and the flange.", "The throttle closes by itself from every position."),
        words = """carburett?ors?|carburateurs?|carburador\p{L}*|carburator[ei]|vergaser|idle (?:speed|mixture)|ralenti|ralentí|leerlauf""",
    )

    private val STEERING = Procedure(
        key = "STEERING",
        name = "Check the steering and the suspension",
        settings = "ball joint track rod end nut damper mounting wheel nuts",
        safety = listOf(STANDS, "A joint that breaks makes the car impossible to steer. Renew doubtful parts, and have the wheel alignment measured after any work on the steering.", "Road springs hold great force. Never loosen a spring without the right compressor."),
        tools = listOf("Jack and axle stands", "Long lever", "Torque wrench", "Lamp", "A helper at the steering wheel"),
        parts = listOf("Joints, bushes and dampers that have play or leak, in pairs for an axle", "New split pins and self-locking nuts"),
        stages = listOf(
            "With the wheels on the ground, let your helper turn the steering wheel a little to and fro. Watch and touch every joint from the steering box to the wheels. All of them have to move at the same moment.",
            "Press each corner of the car down hard and let go. It should come up once and rest. More swings mean tired dampers. Look for oil on them.",
            "Lift the front so the wheels hang. Hold a wheel at the top and the bottom and shake it: play is in the wheel bearing or the ball joints. Then hold it left and right: play is in the track rods or the steering box. Let the helper press the brake: play that disappears then is in the wheel bearing.",
            "Set the lever between the suspension arms and the body and press lightly. Rubber bushes may give way, but not knock, and must not be torn.",
            "Look at all rubber boots. A torn boot lets water in, and the joint wears out within months.",
            "Look at the springs for cracks and at the places where they sit for rust. Compare the height of both sides of the car.",
            "Check that every castellated nut has its split pin, and tighten the bolts of the steering box and the suspension to the torque. Tighten rubber bushes only with the weight of the car on its wheels.",
        ),
        checks = listOf("The steering has no play in the straight-ahead position and comes back by itself.", "Nothing knocks on a rough road.", "The car runs straight with a light hand on the wheel."),
        words = """steering|suspension|ball ?joints?|track rods?|tie rods?|shock absorbers?|dampers?|rotules?|amortisseurs?|dirección|suspensión|rótulas?|amortiguadores?|sterzo|sospension\p{L}*|ammortizzator[ei]|testin[ae]|lenkung|spurstange|stoßdämpfer|aufhängung""",
        onlyChecks = true,
    )

    private val CLUTCH = Procedure(
        key = "CLUTCH",
        name = "Check and adjust the clutch",
        settings = "clutch pedal free play cable adjuster slave cylinder",
        safety = listOf("Take the car out of gear and chock the wheels before anyone touches the pedal.", STANDS),
        tools = listOf("Two spanners for the adjuster and its lock nut", "Ruler", "Bleeding hose and bottle for a hydraulic clutch", "Lamp"),
        parts = listOf("Clutch cable if it is frayed", "Brake fluid for a hydraulic clutch", "Grease"),
        stages = listOf(
            "Press the pedal by hand until you feel the resistance of the clutch, and measure this free way at the pedal with a ruler. Compare it with the manual. Without free play the clutch slips and the bearing wears out, with too much the gears grate.",
            "Find the adjuster: at the end of the cable or on the rod of the slave cylinder, at the clutch lever on the gearbox. Clean the thread and put penetrating oil on it.",
            "Hold the adjuster with one spanner and loosen the lock nut with the other. Turn it in small steps, press the pedal a few times and measure again. Hold it still while you tighten the lock nut.",
            "Look along the whole cable for broken wires and sharp bends, and grease its ends. In a hydraulic system look for fluid at the pedal and under the rubber boot of the slave cylinder. Bleed it when the pedal is soft.",
            "Test for slipping: with the hand brake firmly on and the engine warm, choose the third gear and let the clutch come up slowly at a fast idle. The engine has to stall. If it goes on running, the lining is worn or oily.",
        ),
        checks = listOf("The free play agrees with the manual.", "Reverse gear goes in without grating three seconds after you press the pedal.", "The clutch takes hold in the middle of the way, not at its end."),
        words = """clutch|embrayage|embrague|frizione|kupplung""",
        onlyChecks = true,
    )

    private val HAND_BRAKE = Procedure(
        key = "HAND_BRAKE",
        name = "Adjust the hand brake",
        settings = "hand brake cable adjuster notches lever",
        safety = listOf(STANDS, "Chock the front wheels. The car is not held while you work on the hand brake."),
        tools = listOf("Spanners for the adjuster and its lock nut", "Tool for the adjuster of the brakes", "Penetrating oil and grease", "Pliers for split pins"),
        parts = listOf("Hand brake cable if it is frayed or runs hard", "New split pins"),
        stages = listOf(
            "Adjust the rear brakes at the wheels first, with the hand brake released. A long way of the lever mostly comes from worn or badly adjusted linings, not from the cable.",
            "Lift the rear and turn both wheels by hand. They must be free. If one drags, the cable or the lever at the wheel is rusted.",
            "Follow the cable from the lever to the wheels. Grease the guides and the equaliser that divides the force between both sides. It must stand straight when you pull.",
            "Pull the lever to the notch that the manual gives. Loosen the lock nut and turn the adjuster until both wheels just cannot be turned by hand any more. Tighten the lock nut.",
            "Release the lever. Both wheels must turn freely again. Pull and release it several times and repeat the check.",
        ),
        checks = listOf("Both wheels lock at the same notch.", "The car stands still on a slope with the gear out.", "The drums are not hot after a drive."),
        words = """hand ?brake|parking brake|frein à main|frein de stationnement|freno de mano|freno a mano|handbremse|feststellbremse""",
    )

    private val WHEEL_BEARINGS = Procedure(
        key = "WHEEL_BEARINGS",
        name = "Grease and adjust the wheel bearings",
        settings = "wheel bearing hub nut end float split pin grease",
        safety = listOf(STANDS, DUST, "A hub nut that comes loose costs you the wheel. Always fit a new split pin or lock tab."),
        tools = listOf("Large socket for the hub nut", "Torque wrench", "Pliers for the split pin", "Drift and a hammer for the bearing rings", "Dial gauge if the manual gives an end float", "Clean tray and degreaser"),
        parts = listOf("Wheel bearing grease", "Seal of the hub", "New split pin or lock tab", "Bearings, always with their outer rings"),
        stages = listOf(
            "Lift and secure the car and take off the wheel. With disc brakes take the caliper off and hang it up with wire, with drum brakes slacken the adjuster.",
            "Take off the grease cap, pull the split pin, and undo the nut and the washer. Pull the hub off straight and catch the outer bearing with your hand.",
            "Lever the old seal out and take the inner bearing out. Wash all parts and let them dry. Do not spin a dry bearing with compressed air.",
            "Look at the rollers and the rings under a lamp. Blue colour, pits, scratches or a rough feeling mean new bearings. Drive the outer rings out evenly from inside, and the new ones in until they sound solid.",
            "Press grease into the cage of the bearing with the ball of your hand until it comes out on the other side. Fill the space in the hub only partly, or the grease gets hot.",
            "Put the inner bearing in and drive the new seal in flush, with its lip inwards. Slide the hub on straight, then fit the outer bearing, the washer and the nut.",
            "Turn the hub while you tighten the nut, so the rollers settle. Then loosen it and set it as the manual says. The usual result is a hub that turns easily with play that can just be felt.",
            "Fit a new split pin, bend its ends over, and put the cap on. Fit the brake and the wheel, and tighten the wheel nuts crosswise to the torque.",
        ),
        checks = listOf("The wheel turns quietly, with only a trace of play at the rim.", "The hub is only hand-warm after a drive.", "The brake pedal is firm before you drive."),
        words = """(?:wheel|hub) bearings?|roulements? de (?:roue|moyeu)|rodamientos? de (?:la )?rueda|cuscinett[io] (?:delle? |della )?ruot[ae]|radlager""",
    )

    /** For every other part that is taken off, repaired or renewed: the way a mechanic works on any part. */
    val GENERAL = Procedure(
        key = "GENERAL",
        name = "",
        settings = "torque clearance capacity",
        safety = listOf(
            STANDS,
            "Disconnect the earth cable of the battery before work near electrical parts, fuel or the starter.",
            "When the job is on brakes, steering, suspension or fuel and a step is not clear, let a professional do or check it.",
        ),
        tools = listOf(
            "Spanners and sockets that fit without play",
            "Torque wrench",
            "Penetrating oil and a wire brush",
            "Scraper of plastic or wood for sealing faces",
            "Tray with compartments, labels and a phone for photos",
            "Lamp",
        ),
        parts = listOf(
            "The part itself, compared with the old one before fitting",
            "New gaskets, seals, split pins and self-locking nuts",
            "Fluids that run out and have to be filled in again",
        ),
        stages = listOf(
            "Look at the part and everything fixed to it: which bolts, cables, hoses and linkages lead to it, and what hides it. Take photos from several sides before you loosen anything. Look up the drawing of this assembly in the manual.",
            "Make it safe: ignition off, engine cold, battery disconnected when cables are near. Drain fluids that would run out, or clamp the hoses. Release pressure and spring tension first. Clean the area, so no dirt falls into open holes.",
            "Take off what is in the way, from the outside to the inside. Mark each cable and hose with tape and put the bolts in the tray in the order of the work. Bolts of different length: push them through a piece of card with the outline of the part.",
            "Loosen the fasteners of the part. Clean the threads with the wire brush and let penetrating oil work. Loosen all of them a little first, crosswise, before you take any out. If one does not move, turn it to and fro and warm it up instead of using more force. Support the part before the last one is out.",
            "Take the part off straight. If it sticks, tap it with a rubber mallet and look for a hidden bolt. Never lever between sealing faces. Note the position of shims, washers and seals.",
            "Judge the old part: wear, cracks, play, heat marks. Find out why it failed, or the new one fails too. Look at the neighbours that you only reach now: seals, bearings, hoses.",
            "Clean the sealing faces and threads down to bare metal without scratching them. Compare the new part with the old one, hole by hole, in length, thickness and connections. Turn or move it: it has to run smoothly.",
            "Fit the new part with new gaskets and seals. Oil or grease only what moves or what the manual names, and keep friction faces and electrical contacts dry. Set the part on without force and start every bolt by hand for several turns.",
            "Tighten the bolts crosswise in two or three rounds to the torque of the manual. Bolts through rubber bushes are tightened with the car on its wheels. Fit new split pins and lock tabs.",
            "Connect everything in the opposite order with your photos. Fill in and bleed fluids. Adjust the part as the manual says. Count the bolts and tools that are left: there should be none.",
        ),
        checks = listOf(
            "Nothing leaks, rubs, knocks or is left over.",
            "The function is tested standing still first, then at walking pace, then on an empty road.",
            "Bolts and levels are checked again after the first drive.",
            "Date, odometer and part number are noted.",
        ),
    )

    /** For every other part that is only checked, cleaned, adjusted or lubricated. */
    val GENERAL_CARE = Procedure(
        key = "GENERAL_CARE",
        name = "",
        settings = "clearance torque pressure level play",
        safety = listOf(
            STANDS,
            "Work with the engine off and cold and the ignition key out, unless the check needs a running engine. Then keep hands, hair and sleeves away from the fan and the belts.",
            "When something on brakes, steering, suspension or fuel does not look right, do not drive on, and let a professional look at it.",
        ),
        tools = listOf(
            "Lamp and a small mirror",
            "Cloths, a brush and a cleaner that suits the material",
            "Spanners that fit without play",
            "Measuring tool that suits the value in the manual, such as a ruler, a gauge or a voltmeter",
            "Notebook or phone for the values",
        ),
        parts = listOf(
            "Oil, grease or fluid of the type in the manual",
            "Small parts that are often worn: clips, split pins, seals, bulbs",
        ),
        stages = listOf(
            "Find the part and everything that belongs to it with the drawing in the manual. Look at it before you clean it: fresh oil, rust water, dust and bright rubbing marks show where the fault is.",
            "Clean it, so you can see and measure. Keep water and cleaner away from bearings, electrical plugs, brake linings and the intake.",
            "Look at it with the lamp on all sides, with the mirror also from behind. Search for cracks, wear, torn rubber, loose clips, chafed cables and leaks. Compare the left side with the right side of the car.",
            "Move it by hand: push, pull, turn and shake. It has to move easily and evenly over its whole way, without play, grating or noise. Tighten loose fasteners to the torque of the manual.",
            "Measure what the manual gives a value for, at the temperature and the position it asks for. Measure twice and write the value down with the date. A value that has changed much since the last time says more than one that is just within the limit.",
            "Adjust in small steps when the value is out of range. Loosen the lock nut, turn the adjuster, tighten the lock nut while holding the adjuster, and measure again.",
            "Lubricate what moves with the oil or grease of the manual, a little and only in the joint. Move it several times and wipe off the rest. Top up fluids slowly to the upper mark, with the same type as before.",
            "Decide: good, watch it, or renew it before the next drive. Test the function standing still, and then on a short drive.",
        ),
        checks = listOf(
            "The part works over its whole way, without noise and leaks.",
            "Every value is written down and within the range of the manual.",
            "No cloth, tool or cap is left over.",
        ),
    )

    /** The more exact names come first: "Replace the brake pads" is more than an inspection of the brakes. */
    private val NAMED = listOf(BRAKE_PADS, BRAKE_SHOES, HAND_BRAKE, WHEEL_BEARINGS, CLUTCH, CARBURETTOR, STEERING, TYRES)

    private val BY_JOB = mapOf(
        CarJob.ENGINE_OIL to ENGINE_OIL, CarJob.OIL_FILTER to ENGINE_OIL, CarJob.AIR_FILTER to AIR_FILTER, CarJob.FUEL_FILTER to FUEL_FILTER, CarJob.SPARK_PLUGS to SPARK_PLUGS,
        CarJob.COOLANT to COOLANT, CarJob.BRAKE_FLUID to BRAKE_FLUID, CarJob.GEARBOX_OIL to GEARBOX_OIL, CarJob.AXLE_OIL to AXLE_OIL, CarJob.TIMING_BELT to TIMING_BELT, CarJob.VALVES to VALVES,
        CarJob.IGNITION to IGNITION, CarJob.DRIVE_BELTS to DRIVE_BELTS, CarJob.BRAKES to BRAKES, CarJob.TYRES to TYRES, CarJob.CHASSIS_GREASE to CHASSIS_GREASE, CarJob.BATTERY to BATTERY,
    )

    val all: List<Procedure> = (BY_JOB.values + NAMED + Repairs.all).distinct()

    /** Also those that fit any part. */
    val library: List<Procedure> get() = all + GENERAL + GENERAL_CARE

    private val INSPECTION = Regex("""(?<!\p{L})(?:check|inspect|examin|contrôl|vérif|inspec|comprob|revis|controll|verific|prüf|kontroll)""", RegexOption.IGNORE_CASE)
    private val BLEEDING = Regex("""(?<!\p{L})(?:bleed|purg|sangr|spurg|entlüft)""", RegexOption.IGNORE_CASE)

    /** Beside the words for a change: what is said of parts that are taken off, overhauled or repaired. */
    private val REPAIR = Regex(
        """(?<!\p{L})(?:overhaul|rebuil|recondition|refurbish|repair|refit|install|swap|remov|take off|révis|répar|refaire|démont|dépos|mont(?:er|ar|are)(?!\p{L})|repar|desmont|quitar|ripar|revision(?:ar|e)|smont|überhol|reparier|instand|ausbau|einbau|tausch)""",
        RegexOption.IGNORE_CASE,
    )

    private fun isRepair(text: String) = CarJob.asksForChange(text) || REPAIR.containsMatchIn(text)

    /** What fits any part, for a job that [of] does not find. */
    fun general(text: String): Procedure = if (isRepair(text) || CarJob.saysNoAction(text)) GENERAL else GENERAL_CARE

    /** The procedure for a service or a question, or null when the library has none. */
    fun of(text: String): Procedure? {
        val braking = CarJob.BRAKES.isNamedIn(text) || CarJob.BRAKE_FLUID.isNamedIn(text)
        if (braking && BLEEDING.containsMatchIn(text)) return BRAKE_FLUID
        val named = NAMED.firstOrNull { it.isNamedIn(text) }
        // "Check the brake pads" is an inspection, not a replacement.
        if ((named == BRAKE_PADS || named == BRAKE_SHOES) && INSPECTION.containsMatchIn(text)) return BRAKES
        // Brake fluid also serves the clutch, a "power steering belt" is a belt, and greasing the steering is greasing.
        val job = CarJob.entries.firstOrNull { it.isNamedIn(text) }
        // A timing belt that comes with a water pump is the larger job, and a "water pump belt" is a belt.
        val repair = if (isRepair(text) && (job == null || !job.isChange && job != CarJob.DRIVE_BELTS)) Repairs.all.firstOrNull { it.isNamedIn(text) } else null
        // Pads and shoes are changed at the caliper and the wheel cylinder, but "Replace the discs and pads" is about the discs.
        if (repair != null && !(repair.key == "BRAKE_CYLINDERS" && (named == BRAKE_PADS || named == BRAKE_SHOES))) return repair
        val found = if (named != null && (job == null || !job.isChange && job != CarJob.DRIVE_BELTS && named != STEERING)) named else job?.let(BY_JOB::get) ?: named
        // "Replace the clutch" is another job than looking after it.
        return found?.takeUnless { it.onlyChecks && CarJob.asksForChange(text) && !INSPECTION.containsMatchIn(text) }
    }
}
