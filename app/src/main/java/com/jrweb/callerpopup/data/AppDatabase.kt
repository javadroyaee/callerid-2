package com.jrweb.callerpopup.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [TagEntity::class, CustomerEntity::class, CustomerFieldEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "jrweb_caller_pastel_db"
                ).build()
                INSTANCE = instance
                CoroutineScope(Dispatchers.IO).launch {
                    if (instance.dao().getTagCount() == 0) {
                        instance.dao().insertTag(
                            TagEntity(name = "مشتری کامپیوتر", bgHex = "#FFF3E0", borderHex = "#FFB74D")
                        )
                        instance.dao().insertTag(
                            TagEntity(name = "مشتری سایت", bgHex = "#F3E5F5", borderHex = "#BA68C8")
                        )
                        instance.dao().insertTag(
                            TagEntity(name = "مشتری VPN", bgHex = "#FFEBEE", borderHex = "#E57373")
                        )
                    }
                }
                instance
            }
        }

        fun normalizePhone(phone: String): String {
            val digits = phone.filter { it.isDigit() }
            return if (digits.length >= 10) digits.takeLast(10) else digits
        }
    }
}
