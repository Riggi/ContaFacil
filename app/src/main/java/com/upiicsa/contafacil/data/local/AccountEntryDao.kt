package com.upiicsa.contafacil.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountEntryDao {

    @Query("SELECT * FROM account_entries ORDER BY sort_order ASC, rowid ASC")
    fun observeAll(): Flow<List<AccountEntryEntity>>

    @Query("SELECT * FROM account_entries ORDER BY sort_order ASC, rowid ASC")
    suspend fun getAll(): List<AccountEntryEntity>

    @Query("SELECT MAX(sort_order) FROM account_entries")
    suspend fun getMaxSortOrder(): Int?

    @Query("SELECT COUNT(*) FROM account_entries")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: AccountEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<AccountEntryEntity>)

    @Query("DELETE FROM account_entries WHERE id = :entryId")
    suspend fun deleteById(entryId: String)

    @Query("DELETE FROM account_entries")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAll(entries: List<AccountEntryEntity>) {
        deleteAll()
        if (entries.isNotEmpty()) {
            insertAll(entries)
        }
    }
}
