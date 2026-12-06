package com.upiicsa.contafacil

enum class LineStyle { NORMAL, SECTION, TOTAL, WARNING }

data class StatementLine(
    val label: String,
    val amountCents: Long? = null,
    val style: LineStyle = LineStyle.NORMAL
)

data class IncomeStatement(
    val netSalesCents: Long,
    val costOfSalesCents: Long,
    val grossProfitCents: Long,
    val operatingProfitCents: Long,
    val profitBeforeTaxCents: Long,
    val netIncomeCents: Long,
    val lines: List<StatementLine>,
    val warnings: List<String>
)

data class FinancialPosition(
    val totalAssetsCents: Long,
    val totalCurrentLiabilitiesCents: Long,
    val totalLongTermLiabilitiesCents: Long,
    val totalLiabilitiesCents: Long,
    val totalEquityCents: Long,
    val liabilitiesAndEquityCents: Long,
    val differenceCents: Long,
    val lines: List<StatementLine>,
    val warnings: List<String>
)

data class FinancialReport(
    val income: IncomeStatement,
    val position: FinancialPosition
)

object AccountingCalculator {

    fun calculate(entries: List<AccountEntry>): FinancialReport {

        fun sum(role: AccountRole): Long =
            entries.asSequence()
                .filter { it.role == role }
                .sumOf { it.amountCents }

        val sales = sum(AccountRole.VENTAS)
        val salesReturns = sum(AccountRole.DEVOLUCIONES_VENTAS)
        val combinedSalesAdjustments =
            sum(AccountRole.DEVOLUCIONES_DESCUENTOS_VENTAS)
        val salesDiscounts = sum(AccountRole.DESCUENTOS_VENTAS)

        val netSales =
            sales - salesReturns - combinedSalesAdjustments - salesDiscounts

        val openingInventory = sum(AccountRole.INVENTARIO_INICIAL)
        val purchases = sum(AccountRole.COMPRAS)
        val purchaseExpenses = sum(AccountRole.GASTOS_COMPRA)
        val purchaseReturns = sum(AccountRole.DEVOLUCIONES_COMPRAS)
        val purchaseDiscounts = sum(AccountRole.DESCUENTOS_COMPRAS)
        val closingInventory = sum(AccountRole.INVENTARIO_FINAL)

        val netPurchases =
            purchases + purchaseExpenses - purchaseReturns - purchaseDiscounts

        val goodsAvailable = openingInventory + netPurchases

        val directCostOfSales = sum(AccountRole.COSTO_VENTAS_DIRECTO)

        val hasDirectCostOfSales =
            entries.any { it.role == AccountRole.COSTO_VENTAS_DIRECTO }

        val periodicCostRoles = setOf(
            AccountRole.INVENTARIO_INICIAL,
            AccountRole.COMPRAS,
            AccountRole.GASTOS_COMPRA,
            AccountRole.DEVOLUCIONES_COMPRAS,
            AccountRole.DESCUENTOS_COMPRAS,
            AccountRole.INVENTARIO_FINAL
        )

        val hasPeriodicCostEntries =
            entries.any { it.role in periodicCostRoles }

        // Se usa el costo de ventas directo o el cálculo por inventarios,
        // evitando sumar ambos métodos al mismo tiempo.
        val costOfSales = if (hasDirectCostOfSales) {
            directCostOfSales
        } else {
            goodsAvailable - closingInventory
        }

        val grossProfit = netSales - costOfSales

        val sellingExpenses = sum(AccountRole.GASTOS_VENTA)
        val adminExpenses = sum(AccountRole.GASTOS_ADMINISTRACION)
        val generalExpenses = sum(AccountRole.GASTOS_GENERALES)
        val accountingDepreciation = sum(AccountRole.DEPRECIACION_CONTABLE)

        val operatingProfit =
            grossProfit - sellingExpenses - adminExpenses -
                    generalExpenses - accountingDepreciation

        val financialProducts = sum(AccountRole.PRODUCTOS_FINANCIEROS)
        val financialExpenses = sum(AccountRole.GASTOS_FINANCIEROS)
        val otherProducts = sum(AccountRole.OTROS_PRODUCTOS)
        val otherExpenses = sum(AccountRole.OTROS_GASTOS)
        val fixedAssetSaleCost = sum(AccountRole.COSTO_VENTA_ACTIVO_FIJO)

        val profitBeforeTax =
            operatingProfit + financialProducts - financialExpenses +
                    otherProducts - otherExpenses - fixedAssetSaleCost

        val incomeTaxes = sum(AccountRole.IMPUESTOS_UTILIDAD)
        val netIncome = profitBeforeTax - incomeTaxes

        // Estado de Resultados
        val incomeLines = mutableListOf<StatementLine>()

        incomeLines.add(
            StatementLine("INGRESOS", style = LineStyle.SECTION)
        )

        incomeLines.add(StatementLine("Ingresos", sales))

        if (salesReturns != 0L ||
            entries.any { it.role == AccountRole.DEVOLUCIONES_VENTAS }
        ) {
            incomeLines.add(
                StatementLine("(-) Devoluciones sobre ventas", salesReturns)
            )
        }

        if (combinedSalesAdjustments != 0L ||
            entries.any {
                it.role == AccountRole.DEVOLUCIONES_DESCUENTOS_VENTAS
            }
        ) {
            incomeLines.add(
                StatementLine(
                    "(-) Devoluciones y descuentos sobre ventas",
                    combinedSalesAdjustments
                )
            )
        }

        if (salesDiscounts != 0L ||
            entries.any { it.role == AccountRole.DESCUENTOS_VENTAS }
        ) {
            incomeLines.add(
                StatementLine(
                    "(-) Rebajas y descuentos sobre ventas",
                    salesDiscounts
                )
            )
        }

        incomeLines.add(
            StatementLine("INGRESOS NETOS", netSales, LineStyle.TOTAL)
        )

        incomeLines.add(
            StatementLine("COSTO DE VENTAS", style = LineStyle.SECTION)
        )

        if (hasDirectCostOfSales) {
            incomeLines.add(
                StatementLine(
                    "Costo de ventas",
                    directCostOfSales,
                    LineStyle.TOTAL
                )
            )
        } else if (hasPeriodicCostEntries) {
            incomeLines.add(
                StatementLine("Inventario inicial", openingInventory)
            )
            incomeLines.add(
                StatementLine("Compras", purchases)
            )
            incomeLines.add(
                StatementLine("(+) Gastos de compra", purchaseExpenses)
            )
            incomeLines.add(
                StatementLine("(-) Devoluciones sobre compras", purchaseReturns)
            )
            incomeLines.add(
                StatementLine("(-) Rebajas y descuentos sobre compras", purchaseDiscounts)
            )
            incomeLines.add(
                StatementLine("Compras netas", netPurchases, LineStyle.TOTAL)
            )
            incomeLines.add(
                StatementLine("Mercancía disponible", goodsAvailable, LineStyle.TOTAL)
            )
            incomeLines.add(
                StatementLine("(-) Inventario final", closingInventory)
            )
            incomeLines.add(
                StatementLine("Costo de ventas", costOfSales, LineStyle.TOTAL)
            )
        } else {
            incomeLines.add(
                StatementLine("Costo de ventas no capturado", 0L)
            )
        }

        incomeLines.add(
            StatementLine("Utilidad bruta", grossProfit, LineStyle.TOTAL)
        )

        incomeLines.add(
            StatementLine("GASTOS DE OPERACIÓN", style = LineStyle.SECTION)
        )
        incomeLines.add(
            StatementLine("(-) Gastos de venta", sellingExpenses)
        )
        incomeLines.add(
            StatementLine("(-) Gastos de administración", adminExpenses)
        )
        incomeLines.add(
            StatementLine("(-) Gastos generales (PTU)", generalExpenses)
        )
        incomeLines.add(
            StatementLine("(-) Depreciación contable", accountingDepreciation)
        )
        incomeLines.add(
            StatementLine("Utilidad de operación", operatingProfit, LineStyle.TOTAL)
        )

        incomeLines.add(
            StatementLine("OTROS RESULTADOS", style = LineStyle.SECTION)
        )
        incomeLines.add(
            StatementLine("(+) Productos financieros", financialProducts)
        )
        incomeLines.add(
            StatementLine("(-) Gastos financieros", financialExpenses)
        )
        incomeLines.add(
            StatementLine("(+) Otros productos", otherProducts)
        )
        incomeLines.add(
            StatementLine("(-) Otros gastos", otherExpenses)
        )
        incomeLines.add(
            StatementLine("(-) Costo por venta de activo fijo", fixedAssetSaleCost)
        )
        incomeLines.add(
            StatementLine("Resultado antes de impuestos", profitBeforeTax, LineStyle.TOTAL)
        )
        incomeLines.add(
            StatementLine("(-) Impuestos a la utilidad", incomeTaxes)
        )

        incomeLines.add(
            StatementLine(
                if (netIncome >= 0)
                    "UTILIDAD NETA DEL PERIODO"
                else
                    "PÉRDIDA NETA DEL PERIODO",
                netIncome,
                LineStyle.TOTAL
            )
        )

        val incomeWarnings = mutableListOf<String>()

        if (netSales < 0L) {
            incomeWarnings.add(
                "Las devoluciones y descuentos sobre ventas superan los ingresos registrados."
            )
        }

        if (hasDirectCostOfSales && hasPeriodicCostEntries) {
            incomeWarnings.add(
                "Capturaste Costo de ventas directo y también compras o inventarios. " +
                        "El reporte usa solamente el costo directo; elimina uno de los métodos " +
                        "para evitar confusiones."
            )
        } else if (!hasDirectCostOfSales &&
            hasPeriodicCostEntries &&
            costOfSales < 0L
        ) {
            incomeWarnings.add(
                "El inventario final es mayor que la mercancía disponible; " +
                        "revisa los importes de inventarios y compras."
            )
        }

        // Estado de Situación Financiera
        val currentAssetRoles = setOf(AccountRole.ACTIVO_CIRCULANTE)
        val fixedAssetRoles = setOf(AccountRole.ACTIVO_NO_CIRCULANTE)
        val currentLiabilityRoles = setOf(AccountRole.PASIVO_CORTO_PLAZO)
        val longLiabilityRoles = setOf(AccountRole.PASIVO_LARGO_PLAZO)

        val currentAssets =
            entries.filter { it.role in currentAssetRoles }
                .sumOf { it.amountCents }

        val fixedAssets =
            entries.filter { it.role in fixedAssetRoles }
                .sumOf { it.amountCents }

        val contraAssets = sum(AccountRole.ACTIVO_CONTRA)
        val netFixedAssets = fixedAssets - contraAssets
        val totalAssets = currentAssets + netFixedAssets

        val currentLiabilities =
            entries.filter { it.role in currentLiabilityRoles }
                .sumOf { it.amountCents }

        val longLiabilities =
            entries.filter { it.role in longLiabilityRoles }
                .sumOf { it.amountCents }

        val totalLiabilities = currentLiabilities + longLiabilities

        val capital = sum(AccountRole.CAPITAL)
        val withdrawals = sum(AccountRole.RETIROS)

        val equity = capital - withdrawals + netIncome
        val liabilitiesAndEquity = totalLiabilities + equity
        val difference = totalAssets - liabilitiesAndEquity

        val positionLines = mutableListOf<StatementLine>()

        positionLines.add(
            StatementLine("ACTIVO", style = LineStyle.SECTION)
        )
        positionLines.add(
            StatementLine("Activo a corto plazo / circulante", style = LineStyle.SECTION)
        )

        addAccountRows(positionLines, entries, currentAssetRoles)

        positionLines.add(
            StatementLine("Total activo circulante", currentAssets, LineStyle.TOTAL)
        )

        positionLines.add(
            StatementLine("Activo a largo plazo / no circulante", style = LineStyle.SECTION)
        )

        addAccountRows(positionLines, entries, fixedAssetRoles)

        if (contraAssets > 0L) {
            positionLines.add(
                StatementLine(
                    "CUENTAS COMPLEMENTARIAS DE ACTIVO",
                    style = LineStyle.SECTION
                )
            )

            addAccountRows(
                positionLines,
                entries,
                setOf(AccountRole.ACTIVO_CONTRA),
                amountSign = -1L,
                labelPrefix = "(-) "
            )
        }

        positionLines.add(
            StatementLine("Total activo no circulante", netFixedAssets, LineStyle.TOTAL)
        )
        positionLines.add(
            StatementLine("TOTAL ACTIVO", totalAssets, LineStyle.TOTAL)
        )

        positionLines.add(
            StatementLine("PASIVO", style = LineStyle.SECTION)
        )
        positionLines.add(
            StatementLine("Pasivo a corto plazo", style = LineStyle.SECTION)
        )

        addAccountRows(positionLines, entries, currentLiabilityRoles)

        positionLines.add(
            StatementLine(
                "Total pasivo a corto plazo",
                currentLiabilities,
                LineStyle.TOTAL
            )
        )
        positionLines.add(
            StatementLine("Pasivo a largo plazo", style = LineStyle.SECTION)
        )

        addAccountRows(positionLines, entries, longLiabilityRoles)

        positionLines.add(
            StatementLine(
                "Total pasivo a largo plazo",
                longLiabilities,
                LineStyle.TOTAL
            )
        )
        positionLines.add(
            StatementLine("TOTAL PASIVO", totalLiabilities, LineStyle.TOTAL)
        )

        positionLines.add(
            StatementLine("CAPITAL CONTABLE", style = LineStyle.SECTION)
        )

        addAccountRows(positionLines, entries, setOf(AccountRole.CAPITAL))

        positionLines.add(
            StatementLine("(-) Retiros del propietario", withdrawals)
        )
        positionLines.add(
            StatementLine(
                if (netIncome >= 0)
                    "Utilidad neta del ejercicio"
                else
                    "Pérdida neta del ejercicio",
                netIncome
            )
        )
        positionLines.add(
            StatementLine("TOTAL CAPITAL CONTABLE", equity, LineStyle.TOTAL)
        )
        positionLines.add(
            StatementLine("TOTAL PASIVO + CAPITAL", liabilitiesAndEquity, LineStyle.TOTAL)
        )
        positionLines.add(
            StatementLine(
                "Diferencia (Activo - Pasivo y capital)",
                difference,
                if (difference == 0L) LineStyle.TOTAL else LineStyle.WARNING
            )
        )

        val positionWarnings = mutableListOf<String>()

        if (difference == 0L) {
            positionWarnings.add(
                "La ecuación contable cuadra: Activo = Pasivo + Capital."
            )
        } else {
            positionWarnings.add(
                "El estado no está cuadrado. Existe una diferencia de " +
                        "${Money.format(difference)}; revisa saldos, capital y clasificación de cuentas."
            )
        }

        if (contraAssets > fixedAssets) {
            positionWarnings.add(
                "Las cuentas complementarias de activo superan el valor bruto de los activos " +
                        "no circulantes; revisa la depreciación acumulada registrada."
            )
        }

        if (capital == 0L &&
            entries.any {
                it.role in setOf(
                    AccountRole.ACTIVO_CIRCULANTE,
                    AccountRole.ACTIVO_NO_CIRCULANTE,
                    AccountRole.PASIVO_CORTO_PLAZO,
                    AccountRole.PASIVO_LARGO_PLAZO
                )
            }
        ) {
            positionWarnings.add(
                "No se registró capital ni resultados acumulados. " +
                        "Captura los importes que correspondan al ejercicio."
            )
        }

        return FinancialReport(
            income = IncomeStatement(
                netSales,
                costOfSales,
                grossProfit,
                operatingProfit,
                profitBeforeTax,
                netIncome,
                incomeLines,
                incomeWarnings
            ),
            position = FinancialPosition(
                totalAssets,
                currentLiabilities,
                longLiabilities,
                totalLiabilities,
                equity,
                liabilitiesAndEquity,
                difference,
                positionLines,
                positionWarnings
            )
        )
    }

    private fun addAccountRows(
        destination: MutableList<StatementLine>,
        entries: List<AccountEntry>,
        roles: Set<AccountRole>,
        amountSign: Long = 1L,
        labelPrefix: String = ""
    ) {
        val names = (
                AccountCatalog.templates.filter { it.role in roles }.map { it.name } +
                        entries.filter { it.role in roles }.map { it.accountName }
                ).distinct()

        names.forEach { name ->
            val amount = entries
                .filter { it.accountName == name && it.role in roles }
                .sumOf { it.amountCents }

            if (amount != 0L) {
                destination.add(
                    StatementLine(labelPrefix + name, amount * amountSign)
                )
            }
        }
    }
}