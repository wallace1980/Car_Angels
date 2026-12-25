package com.carangels.app.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.time.Instant
import java.time.ZoneId

/**
 * Turns the free-text mileage into a number, puts each car's messages in a conversation, and adds websites and
 * services. The statements must match schemas/3.json; Migration2To3Test checks that.
 */
object Migration2To3 : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        NEW_TABLES.forEach(db::execSQL)
        db.execSQL("ALTER TABLE documents ADD COLUMN sourceUrl TEXT")
        moveCars(db)
        moveMessages(db)
    }

    /** Foreign keys are off during a migration, so dropping the old table leaves the documents alone. */
    private fun moveCars(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `cars_new` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `make` TEXT NOT NULL, " +
                "`model` TEXT NOT NULL, `year` INTEGER, `engine` TEXT NOT NULL, `odometerKm` INTEGER, `unit` TEXT NOT NULL, " +
                "`country` TEXT, `historic` INTEGER NOT NULL, `chassisNumber` TEXT NOT NULL, `description` TEXT NOT NULL, " +
                "`photo` TEXT, `photoCredit` TEXT, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "INSERT INTO cars_new (id, name, make, model, year, engine, odometerKm, unit, country, historic, chassisNumber, description, " +
                "photo, photoCredit, createdAt) SELECT id, name, make, model, year, engine, NULL, ?, NULL, 0, chassisNumber, description, " +
                "photo, photoCredit, createdAt FROM cars",
            arrayOf(DEFAULT_UNIT.name),
        )
        db.query("SELECT id, mileage, createdAt FROM cars WHERE trim(mileage) != ''").use { row ->
            while (row.moveToNext()) {
                val id = row.getString(0)
                val typed = row.getString(1).trim()
                val mileage = Mileage.parse(typed)
                if (mileage == null) {
                    db.execSQL(
                        "UPDATE cars_new SET description = trim(description || char(10) || ?) WHERE id = ?",
                        arrayOf("Mileage: $typed", id),
                    )
                } else {
                    val unit = mileage.unit ?: DEFAULT_UNIT
                    val km = unit.toKm(mileage.value)
                    val day = Instant.ofEpochMilli(row.getLong(2)).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
                    db.execSQL("UPDATE cars_new SET odometerKm = ?, unit = ? WHERE id = ?", arrayOf<Any>(km, unit.name, id))
                    db.execSQL("INSERT INTO odometer (carId, readOn, km) VALUES (?, ?, ?)", arrayOf<Any>(id, day, km))
                }
            }
        }
        db.execSQL("DROP TABLE cars")
        db.execSQL("ALTER TABLE cars_new RENAME TO cars")
    }

    private fun moveMessages(db: SupportSQLiteDatabase) {
        db.execSQL(
            "INSERT INTO conversations (carId, title, useWeb, updatedAt) SELECT m.carId, " +
                "coalesce((SELECT substr(q.text, 1, 80) FROM messages q WHERE q.carId = m.carId AND q.role = 'OWNER' ORDER BY q.id LIMIT 1), " +
                "'Conversation'), 0, max(m.sentAt) FROM messages m GROUP BY m.carId",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `messages_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`conversationId` INTEGER NOT NULL, `role` TEXT NOT NULL, `text` TEXT NOT NULL, `sentAt` INTEGER NOT NULL, " +
                "FOREIGN KEY(`conversationId`) REFERENCES `conversations`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL(
            "INSERT INTO messages_new (id, conversationId, role, text, sentAt) " +
                "SELECT m.id, c.id, m.role, m.text, m.sentAt FROM messages m JOIN conversations c ON c.carId = m.carId",
        )
        db.execSQL("DROP TABLE messages")
        db.execSQL("ALTER TABLE messages_new RENAME TO messages")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_conversationId` ON `messages` (`conversationId`)")
    }

    private val DEFAULT_UNIT get() = HomeCountry.unitFor(HomeCountry.ofPhone())

    private val NEW_TABLES = listOf(
            "CREATE TABLE IF NOT EXISTS `conversations` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`carId` TEXT NOT NULL, `title` TEXT NOT NULL, `useWeb` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                "FOREIGN KEY(`carId`) REFERENCES `cars`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE INDEX IF NOT EXISTS `index_conversations_carId` ON `conversations` (`carId`)",
            "CREATE TABLE IF NOT EXISTS `message_links` (`messageId` INTEGER NOT NULL, `position` INTEGER NOT NULL, " +
                "`title` TEXT NOT NULL, `url` TEXT NOT NULL, PRIMARY KEY(`messageId`, `position`), " +
                "FOREIGN KEY(`messageId`) REFERENCES `messages`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE TABLE IF NOT EXISTS `websites` (`id` TEXT NOT NULL, `carId` TEXT NOT NULL, `url` TEXT NOT NULL, " +
                "`addedAt` INTEGER NOT NULL, `scannedAt` INTEGER, `documentsFound` INTEGER NOT NULL, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`carId`) REFERENCES `cars`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_websites_carId_url` ON `websites` (`carId`, `url`)",
            "CREATE TABLE IF NOT EXISTS `service_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`carId` TEXT NOT NULL, `title` TEXT NOT NULL, `everyKm` INTEGER, `everyMonths` INTEGER, `documentId` TEXT, " +
                "`page` INTEGER, `url` TEXT, " +
                "FOREIGN KEY(`carId`) REFERENCES `cars`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                "FOREIGN KEY(`documentId`) REFERENCES `documents`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
            "CREATE INDEX IF NOT EXISTS `index_service_items_carId` ON `service_items` (`carId`)",
            "CREATE INDEX IF NOT EXISTS `index_service_items_documentId` ON `service_items` (`documentId`)",
            "CREATE TABLE IF NOT EXISTS `service_records` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`itemId` INTEGER NOT NULL, `doneOn` INTEGER NOT NULL, `odometerKm` INTEGER, `note` TEXT NOT NULL, " +
                "FOREIGN KEY(`itemId`) REFERENCES `service_items`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE INDEX IF NOT EXISTS `index_service_records_itemId` ON `service_records` (`itemId`)",
            "CREATE TABLE IF NOT EXISTS `odometer` (`carId` TEXT NOT NULL, `readOn` INTEGER NOT NULL, " +
                "`km` INTEGER NOT NULL, PRIMARY KEY(`carId`, `readOn`), " +
                "FOREIGN KEY(`carId`) REFERENCES `cars`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE TABLE IF NOT EXISTS `inspections` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`carId` TEXT NOT NULL, `inspectedOn` INTEGER NOT NULL, `odometerKm` INTEGER, `result` TEXT NOT NULL, " +
                "`validUntil` INTEGER, " +
                "FOREIGN KEY(`carId`) REFERENCES `cars`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE INDEX IF NOT EXISTS `index_inspections_carId` ON `inspections` (`carId`)",
            "CREATE TABLE IF NOT EXISTS `inspection_faults` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`inspectionId` INTEGER NOT NULL, `description` TEXT NOT NULL, `level` TEXT NOT NULL, " +
                "`fixed` INTEGER NOT NULL, " +
                "FOREIGN KEY(`inspectionId`) REFERENCES `inspections`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE INDEX IF NOT EXISTS `index_inspection_faults_inspectionId` ON `inspection_faults` (`inspectionId`)",
    )
}

/** A mileage as owners typed it in version 0.2, for example "84,000 km" or "52k miles". */
data class Mileage(val value: Int, val unit: DistanceUnit?) {
    companion object {
        private val TEXT = Regex("""(\d{1,3}(?:[,. \u00a0\u202f]\d{3})+|\d{1,7})\s*(k)?\s*(km|kms|kilomet(?:er|re)s?|mi|miles?)?\.?""", RegexOption.IGNORE_CASE)

        /** @return null when there is anything else in the text, so that nothing the owner wrote gets lost */
        fun parse(text: String): Mileage? {
            val (number, thousands, unit) = TEXT.matchEntire(text.trim())?.destructured ?: return null
            val value = number.filter(Char::isDigit).toInt() * if (thousands.isEmpty()) 1 else 1000
            return Mileage(value, if (unit.isEmpty()) null else if (unit.startsWith("k", ignoreCase = true)) DistanceUnit.KM else DistanceUnit.MILES)
                .takeIf { value <= 9_999_999 }
        }
    }
}
