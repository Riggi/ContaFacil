package com.upiicsa.contafacil.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.upiicsa.contafacil.AccountEntry
import com.upiicsa.contafacil.AccountRole

@Entity(tableName = "account_entries")
data class AccountEntryEntity(
    @PrimaryKey
    val id: String,
    @ColumnInfo(name = "account_name")
    val accountName: String,
    @ColumnInfo(name = "role")
    val role: AccountRole,
    @ColumnInfo(name = "amount_cents")
    val amountCents: Long,
    @ColumnInfo(name = "sort_order")
    val sortOrder: Int,
    @ColumnInfo(name = "updated_at_millis")
    val updatedAtMillis: Long
)

fun AccountEntryEntity.toDomain(): AccountEntry = AccountEntry(
    id = id,
    accountName = accountName,
    role = role,
    amountCents = amountCents
)

fun AccountEntry.toEntity(
    sortOrder: Int,
    updatedAtMillis: Long = System.currentTimeMillis()
): AccountEntryEntity = AccountEntryEntity(
    id = id,
    accountName = accountName,
    role = role,
    amountCents = amountCents,
    sortOrder = sortOrder,
    updatedAtMillis = updatedAtMillis
)
