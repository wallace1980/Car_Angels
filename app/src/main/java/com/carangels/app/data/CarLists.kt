package com.carangels.app.data

/** A model and the years it was built, as far as collectors agree on them. */
data class ListedModel(val name: String, val from: Int, val to: Int)

/**
 * Suggestions for the form of a car, so the owner types less. They only help: every field also takes any other text.
 */
object CarLists {
    private const val DATA = """
Abarth: 595 1963-1971, 695 1964-1971, 850 TC 1960-1968, 1000 TC 1962-1970, 124 Rallye 1972-1975
AC: Ace 1953-1963, Aceca 1954-1963, Cobra 1962-1967, 428 1965-1973, 3000 ME 1979-1984
Alfa Romeo: 1900 1950-1959, 2600 1962-1968, Giulia 1962-1978, Giulia GT 1963-1977, Giulietta 1954-1965, GTV6 1980-1987, Montreal 1970-1977, Spider 1966-1994, SZ 1989-1991, Alfasud 1971-1989
Alpine: A106 1955-1961, A108 1958-1965, A110 1963-1977, A310 1971-1984, GTA 1985-1991, A610 1991-1995
Aston Martin: DB2 1950-1953, DB4 1958-1963, DB5 1963-1965, DB6 1965-1970, DBS 1967-1972, V8 1969-1989, V8 Vantage 1977-1989, Lagonda 1976-1990, DB7 1994-2004
Audi: 100 Coupé S 1970-1976, 80 1972-1996, Quattro 1980-1991, Sport Quattro 1983-1984, RS2 Avant 1994-1995, V8 1988-1993
Austin: Seven 1922-1939, A30 1951-1956, A35 1956-1968, A40 1947-1967, Mini 1959-2000, 1100 1963-1974, Allegro 1973-1982
Austin-Healey: 100 1953-1956, 100-6 1956-1959, 3000 1959-1967, Sprite 1958-1971
Autobianchi: A112 1969-1986, Bianchina 1957-1970, Stellina 1963-1965
Bentley: 3 Litre 1921-1929, 4½ Litre 1927-1931, Mark VI 1946-1952, R Type 1952-1955, S1 1955-1959, S2 1959-1962, S3 1962-1965, T1 1965-1977, Turbo R 1985-1999
BMW: 501 1952-1958, 503 1956-1959, 507 1956-1959, Isetta 1955-1962, 700 1959-1965, 1602 1966-1977, 2002 1968-1976, 2002 Turbo 1973-1974, 3.0 CSL 1971-1975, M1 1978-1981, 323i 1977-1991, 635 CSi 1978-1989, M3 E30 1986-1991, M5 E28 1984-1988, Z1 1989-1991, Z8 1999-2003
Bugatti: Type 35 1924-1931, Type 51 1931-1935, Type 57 1934-1940, EB110 1991-1995
Buick: Riviera 1963-1999, Skylark 1953-1998, Roadmaster 1936-1996, Electra 1959-1990, Grand National 1982-1987
Cadillac: Eldorado 1953-2002, DeVille 1949-2005, Series 62 1940-1964, Fleetwood 1927-1996, Allanté 1987-1993
Caterham: Seven 1973-2026
Chevrolet: Bel Air 1950-1975, Camaro 1967-2002, Chevelle 1964-1977, Corvette C1 1953-1962, Corvette C2 1963-1967, Corvette C3 1968-1982, Corvette C4 1984-1996, El Camino 1959-1987, Impala 1958-1985, Nova 1962-1979, C10 1960-1987, Corvair 1960-1969
Chrysler: 300 1955-1971, New Yorker 1940-1996, Imperial 1926-1954, Town & Country 1941-1988
Citroën: Traction Avant 1934-1957, 2CV 1948-1990, DS 1955-1975, ID 1957-1969, Ami 1961-1978, Dyane 1967-1983, Méhari 1968-1987, SM 1970-1975, GS 1970-1986, CX 1974-1991, Type H 1947-1981
Daimler: SP250 1959-1964, V8 250 1962-1969, DS420 1968-1992, Double Six 1972-1997
Datsun: 240Z 1969-1973, 260Z 1974-1978, 280Z 1975-1978, 280ZX 1978-1983, 510 1967-1973, Fairlady 1959-1970
DeLorean: DMC-12 1981-1983
De Tomaso: Mangusta 1967-1971, Pantera 1971-1992, Longchamp 1972-1989
Dodge: Charger 1966-1978, Challenger 1970-1974, Dart 1960-1976, Viper 1992-2002, Coronet 1949-1976
Facel Vega: FVS 1954-1958, HK500 1958-1961, Facellia 1960-1963, Facel II 1961-1964
Ferrari: 250 GT 1954-1964, 275 GTB 1964-1968, 330 GT 1963-1967, 365 GTB/4 Daytona 1968-1973, Dino 246 GT 1969-1974, 308 GTB 1975-1985, 328 GTB 1985-1989, 348 1989-1995, 400 1976-1989, 512 BB 1976-1984, Mondial 1980-1993, Testarossa 1984-1991, F355 1994-1999, F40 1987-1992, 456 1992-2003, 550 Maranello 1996-2001
Fiat: Topolino 1936-1955, 500 1957-1975, 600 1955-1969, 850 1964-1973, 1100 1937-1969, 124 1966-1974, 124 Spider 1966-1985, 126 1972-2000, 127 1971-1983, 128 1969-1985, 130 1969-1977, Dino 1966-1973, X1/9 1972-1989, Barchetta 1995-2005, Coupé 1993-2000
Ford: Model T 1908-1927, Model A 1927-1931, Thunderbird 1955-1997, Mustang 1964-1973, Mustang II 1974-1978, F-100 1953-1983, Bronco 1966-1996, GT40 1964-1969, Anglia 1939-1967, Cortina 1962-1982, Capri 1968-1986, Escort RS 1968-1996, Sierra RS Cosworth 1986-1992, Taunus 1939-1982, Granada 1972-1985
Hispano-Suiza: H6 1919-1933, J12 1931-1938, K6 1934-1937
Honda: S600 1964-1966, S800 1966-1970, CRX 1983-1991, NSX 1990-2005, S2000 1999-2009, Integra Type R 1995-2001
Iso: Rivolta 1962-1970, Grifo 1963-1974, Fidia 1967-1975, Lele 1969-1974
Jaguar: SS 100 1936-1940, XK 120 1948-1954, XK 140 1954-1957, XK 150 1957-1961, Mark II 1959-1969, E-Type 1961-1975, S-Type 1963-1968, Mark X 1961-1970, XJ6 1968-1992, XJ12 1972-1997, XJ-S 1975-1996, XJ220 1992-1994, XK8 1996-2006
Jeep: CJ-2A 1945-1949, CJ-5 1954-1983, CJ-7 1976-1986, Wagoneer 1962-1991, Willys MB 1941-1945
Jensen: 541 1954-1963, C-V8 1962-1966, Interceptor 1966-1976, Healey 1972-1976
Lamborghini: 350 GT 1964-1966, 400 GT 1966-1968, Miura 1966-1973, Espada 1968-1978, Islero 1968-1969, Jarama 1970-1976, Urraco 1972-1979, Countach 1974-1990, Jalpa 1981-1988, LM002 1986-1993, Diablo 1990-2001
Lancia: Lambda 1922-1931, Aprilia 1937-1949, Aurelia 1950-1958, Appia 1953-1963, Flaminia 1957-1970, Flavia 1961-1971, Fulvia 1963-1976, Stratos 1973-1978, Beta 1972-1984, Gamma 1976-1984, 037 1982-1984, Delta Integrale 1987-1994, Thema 8.32 1986-1992
Land Rover: Series I 1948-1958, Series II 1958-1971, Series III 1971-1985, Defender 1983-2016, Range Rover Classic 1970-1996
Lincoln: Continental 1939-2002, Zephyr 1936-1942, Mark III 1968-1971
Lotus: Seven 1957-1972, Elite 1957-1963, Elan 1962-1975, Europa 1966-1975, Cortina 1963-1970, Esprit 1976-2004, Eclat 1974-1982, Excel 1982-1992, Elise 1996-2021
Maserati: A6 1947-1956, 3500 GT 1957-1964, Sebring 1962-1968, Mistral 1963-1970, Quattroporte 1963-2012, Ghibli 1967-1973, Indy 1969-1975, Bora 1971-1978, Merak 1972-1983, Khamsin 1974-1982, Biturbo 1981-1994
Matra: Djet 1962-1967, M530 1967-1973, Bagheera 1973-1980, Murena 1980-1983, Rancho 1977-1984
Mazda: Cosmo 1967-1972, RX-3 1971-1978, RX-7 1978-2002, MX-5 1989-2026
Mercedes-Benz: 170 1931-1955, 190 SL 1955-1963, 220 S 1956-1959, 300 SL 1954-1963, 300 Adenauer 1951-1962, 230 SL 1963-1967, 250 SL 1966-1968, 280 SL Pagoda 1967-1971, 350 SL 1971-1980, 450 SL 1971-1980, 500 SL 1980-1998, 600 1963-1981, 280 SE 1965-1980, 450 SEL 6.9 1975-1980, 190 E 2.3-16 1983-1988, 500 E 1990-1994, W123 1975-1986, W124 1984-1997, G-Class 1979-2018
Mercury: Cougar 1967-2002, Eight 1939-1951, Comet 1960-1977
Messerschmitt: KR175 1953-1955, KR200 1955-1964
MG: T-Type 1936-1955, MGA 1955-1962, MGB 1962-1980, MGB GT 1965-1980, MGC 1967-1969, Midget 1961-1979, Magnette 1953-1968, RV8 1992-1995
Mini: Cooper 1961-1971, Cooper S 1963-1971, Clubman 1969-1980, Moke 1964-1993, 1000 1967-2000
Mitsubishi: Colt Galant GTO 1970-1977, Pajero 1982-2021, Lancer Evolution 1992-2016, 3000GT 1990-2000
Morgan: 3-Wheeler 1911-1952, 4/4 1936-2018, Plus 4 1950-2020, Plus 8 1968-2004
Morris: Minor 1948-1971, Oxford 1948-1971, Eight 1935-1948
Nissan: Skyline GT-R 1969-2002, 300ZX 1983-2000, Figaro 1991-1991, Silvia 1965-2002, Patrol 1951-2013
NSU: Prinz 1958-1973, TT 1965-1972, Ro 80 1967-1977, Wankel Spider 1964-1967
Oldsmobile: Cutlass 1961-1999, 442 1964-1987, Toronado 1966-1992, Eighty-Eight 1949-1999
Opel: GT 1968-1973, Manta 1970-1988, Kadett 1936-1991, Rekord 1953-1986, Kapitän 1938-1970, Commodore 1967-1982
Packard: Eight 1924-1950, Caribbean 1953-1956, Clipper 1941-1957
Panhard: Dyna Z 1954-1959, PL 17 1959-1965, 24 1964-1967
Peugeot: 201 1929-1937, 202 1938-1949, 203 1948-1960, 403 1955-1966, 404 1960-1975, 504 1968-1983, 504 Coupé 1969-1983, 205 GTI 1984-1994, 205 Turbo 16 1984-1985, 304 1969-1980, 106 Rallye 1993-1998
Plymouth: Barracuda 1964-1974, Road Runner 1968-1980, Fury 1956-1978, Prowler 1997-2002
Pontiac: GTO 1964-1974, Firebird 1967-2002, Trans Am 1969-2002, Bonneville 1957-2005, Fiero 1984-1988
Porsche: 356 1948-1965, 911 1964-1989, 911 T 1967-1973, 911 S 1966-1977, 911 E 1968-1973, 911 Carrera RS 1972-1973, 911 SC 1978-1983, 911 Carrera 3.2 1984-1989, 911 Turbo 1975-1989, 912 1965-1969, 914 1969-1976, 924 1976-1988, 928 1977-1995, 944 1982-1991, 959 1986-1993, 964 1989-1994, 968 1991-1995, 993 1994-1998, 996 1997-2005, Boxster 986 1996-2004
Reliant: Scimitar 1964-1986, Robin 1973-2001, Regal 1953-1973
Renault: 4CV 1947-1961, Dauphine 1956-1967, Caravelle 1958-1968, Floride 1958-1962, 4 1961-1994, 5 1972-1985, 5 Turbo 1980-1986, 8 Gordini 1964-1970, 12 Gordini 1970-1974, 16 1965-1980, Alpine 5 1976-1984, Clio Williams 1993-1996, Sport Spider 1996-1999, Frégate 1951-1960
Rolls-Royce: Silver Ghost 1906-1926, Phantom I 1925-1931, 20/25 1929-1936, Silver Dawn 1949-1955, Silver Cloud 1955-1966, Silver Shadow 1965-1980, Corniche 1971-1995, Silver Spirit 1980-1998
Rover: P4 1949-1964, P5 1958-1973, P6 1963-1977, SD1 1976-1986
Saab: 92 1949-1956, 93 1955-1960, 95 1959-1978, 96 1960-1980, Sonett 1966-1974, 99 1968-1984, 900 1978-1993
Shelby: Cobra 1962-1967, GT350 1965-1970, GT500 1967-1970
Simca: Aronde 1951-1964, 1000 1961-1978, 1100 1967-1985, Vedette 1954-1961
Studebaker: Avanti 1962-1963, Champion 1939-1958, Golden Hawk 1956-1958, Lark 1959-1966
Subaru: 360 1958-1971, SVX 1991-1996, Impreza 22B 1998-1999, Impreza WRX 1992-2007
Sunbeam: Alpine 1953-1968, Tiger 1964-1967, Rapier 1955-1976
Talbot: Lago T26 1946-1955, Sunbeam Lotus 1979-1981, Samba 1981-1986
Toyota: 2000GT 1967-1970, Celica 1970-2006, Corolla AE86 1983-1987, Land Cruiser FJ40 1960-1984, MR2 1984-2007, Supra 1978-2002
Trabant: P50 1957-1962, 601 1963-1990
Triumph: TR2 1953-1955, TR3 1955-1962, TR4 1961-1967, TR5 1967-1968, TR6 1968-1976, TR7 1974-1981, Spitfire 1962-1980, GT6 1966-1973, Stag 1970-1977, Herald 1959-1971, Dolomite 1972-1980
TVR: Grantura 1958-1967, Griffith 1991-2002, Chimaera 1992-2003, M Series 1972-1979, Tasmin 1980-1987
Venturi: 210 1987-1996, 260 1989-1996, 400 GT 1994-1997
Volkswagen: Beetle 1938-2003, Karmann Ghia 1955-1974, Type 2 T1 1950-1967, Type 2 T2 1967-1979, Type 3 1961-1973, Type 181 1968-1983, Golf GTI 1976-1992, Scirocco 1974-1992, Corrado 1988-1995
Volvo: PV444 1944-1958, PV544 1958-1965, P1800 1961-1973, Amazon 1956-1970, 140 1966-1974, 240 1974-1993, 850 T-5R 1994-1995
"""

    private val models: Map<String, List<ListedModel>> by lazy {
        DATA.trim().lines().associate { line ->
            val (make, list) = line.split(": ", limit = 2)
            make to list.split(", ").map { entry ->
                val years = entry.substringAfterLast(' ')
                ListedModel(entry.substringBeforeLast(' '), years.substringBefore('-').toInt(), years.substringAfter('-').toInt())
            }
        }
    }

    val makes: List<String> get() = models.keys.toList()

    private fun modelsOf(make: String) = models.entries.find { it.key.equals(make.trim(), ignoreCase = true) }?.value.orEmpty()

    fun models(make: String): List<String> = modelsOf(make).map { it.name }

    /** The years a model was built, or null when it is not listed. */
    fun years(make: String, model: String): IntRange? =
        modelsOf(make).find { it.name.equals(model.trim(), ignoreCase = true) }?.let { it.from..it.to }

    /** Values that are written the same in every language. The others are texts of the app. */
    fun values(field: SpecField): List<String> = when (field) {
        SpecField.TYRES -> listOf(
            "125 R 12", "135 R 13", "135 R 15", "145 R 10", "145 R 13", "145 R 15", "155 R 13", "155 R 15", "165 R 13", "165 R 14", "165 R 15", "175 R 13", "175 R 14",
            "185 R 14", "185 R 15", "185/70 R 13", "185/70 R 14", "185/70 R 15", "195/70 R 14", "195/60 R 15", "205/70 R 14", "205/70 R 15", "205/55 R 16", "215/60 R 15",
            "225/50 R 16", "6.00-16", "5.60-15", "6.40-15",
        )
        SpecField.ENGINE_OIL -> listOf("20W-50", "15W-40", "10W-40", "10W-60", "10W-30", "5W-40", "SAE 30", "SAE 40", "SAE 50")
        SpecField.GEARBOX_OIL -> listOf("SAE 80W-90 GL-4", "SAE 80W-90 GL-5", "SAE 75W-90 GL-4", "SAE 90 GL-4", "SAE 90 GL-5", "SAE 30", "20W-50", "ATF Dexron II", "ATF Dexron III", "ATF Type F")
        SpecField.BRAKE_FLUID -> listOf("DOT 3", "DOT 4", "DOT 5", "DOT 5.1", "LHM", "LHS")
        SpecField.SPARK_PLUGS -> listOf("NGK BP5ES", "NGK BP6ES", "NGK BP7ES", "NGK B7ES", "NGK B8ES", "NGK BPR6ES", "Bosch W7DC", "Bosch W5DC", "Bosch W8AC", "Champion N9Y", "Champion N9YC", "Champion N12Y", "Champion UN12Y", "Champion L82C")
        SpecField.VOLTAGE -> listOf("12 V", "6 V", "24 V")
        SpecField.BATTERY -> listOf("12 V 36 Ah", "12 V 44 Ah", "12 V 55 Ah", "12 V 60 Ah", "12 V 70 Ah", "12 V 80 Ah", "6 V 66 Ah", "6 V 77 Ah")
        SpecField.FINAL_DRIVE -> listOf("3.07:1", "3.31:1", "3.54:1", "3.73:1", "3.90:1", "4.10:1", "4.22:1", "4.43:1")
        else -> emptyList()
    }

    /** The entries that fit what was typed: those that start with it first. All of them while the field is empty or complete. */
    fun matching(typed: String, all: List<String>): List<String> {
        val text = typed.trim()
        if (text.isEmpty() || all.any { it.equals(text, ignoreCase = true) }) return all
        val (start, inside) = all.filter { it.contains(text, ignoreCase = true) }.partition { it.startsWith(text, ignoreCase = true) }
        return start + inside
    }
}
