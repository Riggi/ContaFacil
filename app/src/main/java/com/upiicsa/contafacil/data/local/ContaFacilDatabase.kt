package com.upiicsa.contafacil.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [AccountEntryEntity::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(AccountRoleConverters::class)
abstract class ContaFacilDatabase : RoomDatabase() {

    abstract fun accountEntryDao(): AccountEntryDao

    companion object {
        const val DATABASE_NAME = "conta_facil.db"

        @Volatile
        private var instance: ContaFacilDatabase? = null

        fun getInstance(context: Context): ContaFacilDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ContaFacilDatabase::class.java,
                    DATABASE_NAME
                ).build().also { instance = it }
            }
        }
    }
}
