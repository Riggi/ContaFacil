package com.upiicsa.contafacil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountingCalculatorTest {
    @Test
    fun calculatesNetSalesAndCostOfSales() {
        val entries = listOf(
            AccountEntry(accountName = "Ventas", role = AccountRole.VENTAS, amountCents = 1_000_000),
            AccountEntry(accountName = "Devoluciones sobre ventas", role = AccountRole.DEVOLUCIONES_VENTAS, amountCents = 50_000),
            AccountEntry(accountName = "Rebajas y descuentos sobre ventas", role = AccountRole.DESCUENTOS_VENTAS, amountCents = 20_000),
            AccountEntry(accountName = "Inventario inicial", role = AccountRole.INVENTARIO_INICIAL, amountCents = 100_000),
            AccountEntry(accountName = "Compras", role = AccountRole.COMPRAS, amountCents = 400_000),
            AccountEntry(accountName = "Gastos de compra", role = AccountRole.GASTOS_COMPRA, amountCents = 20_000),
            AccountEntry(accountName = "Devoluciones sobre compras", role = AccountRole.DEVOLUCIONES_COMPRAS, amountCents = 10_000),
            AccountEntry(accountName = "Inventario final", role = AccountRole.INVENTARIO_FINAL, amountCents = 150_000)
        )

        val result = AccountingCalculator.calculate(entries)

        assertEquals(930_000L, result.income.netSalesCents)
        assertEquals(410_000L, result.income.lines.first { it.label == "Compras netas" }.amountCents)
        assertEquals(360_000L, result.income.costOfSalesCents)
        assertEquals(570_000L, result.income.grossProfitCents)
    }

    @Test
    fun includesNetIncomeInEquityAndCanBalanceEquation() {
        val entries = listOf(
            AccountEntry(accountName = "Caja", role = AccountRole.ACTIVO_CIRCULANTE, amountCents = 12_000_000),
            AccountEntry(accountName = "Capital social", role = AccountRole.CAPITAL, amountCents = 4_000_000),
            AccountEntry(accountName = "Ventas", role = AccountRole.VENTAS, amountCents = 10_000_000),
            AccountEntry(accountName = "Gastos de administración", role = AccountRole.GASTOS_ADMINISTRACION, amountCents = 2_000_000)
        )

        val result = AccountingCalculator.calculate(entries)

        assertEquals(8_000_000L, result.income.netIncomeCents)
        assertEquals(12_000_000L, result.position.liabilitiesAndEquityCents)
        assertEquals(0L, result.position.differenceCents)
        assertTrue(result.position.warnings.first().contains("cuadra"))
    }

    @Test
    fun warnsWhenClosingInventoryExceedsGoodsAvailable() {
        val entries = listOf(
            AccountEntry(accountName = "Inventario inicial", role = AccountRole.INVENTARIO_INICIAL, amountCents = 100_000),
            AccountEntry(accountName = "Compras", role = AccountRole.COMPRAS, amountCents = 200_000),
            AccountEntry(accountName = "Inventario final", role = AccountRole.INVENTARIO_FINAL, amountCents = 450_000)
        )

        val result = AccountingCalculator.calculate(entries)

        assertTrue(result.income.costOfSalesCents < 0L)
        assertTrue(result.income.warnings.any { it.contains("inventario final", ignoreCase = true) })
    }
}
