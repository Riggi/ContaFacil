package com.upiicsa.contafacil.data.local

import androidx.room.TypeConverter
import com.upiicsa.contafacil.AccountRole

class AccountRoleConverters {

    @TypeConverter
    fun fromAccountRole(role: AccountRole): String = role.name

    @TypeConverter
    fun toAccountRole(value: String): AccountRole =
        runCatching { AccountRole.valueOf(value) }
            .getOrDefault(AccountRole.GASTOS_GENERALES)
}
