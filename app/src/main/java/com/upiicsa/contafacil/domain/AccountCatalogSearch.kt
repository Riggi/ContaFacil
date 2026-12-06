package com.upiicsa.contafacil.domain

import com.upiicsa.contafacil.AccountCatalog
import com.upiicsa.contafacil.AccountRole
import com.upiicsa.contafacil.AccountTemplate
import java.text.Normalizer

data class CustomRoleOption(
    val label: String,
    val role: AccountRole
)

object AccountCatalogSearch {

    const val MAX_ENTRIES = 100

    // Las ocho clasificaciones contables disponibles al registrar una cuenta personalizada.
    val customRoleOptions: List<CustomRoleOption> = listOf(
        CustomRoleOption("Activo Circulante", AccountRole.ACTIVO_CIRCULANTE),
        CustomRoleOption("Activo no Circulante", AccountRole.ACTIVO_NO_CIRCULANTE),
        CustomRoleOption("Cuentas Complementarias", AccountRole.ACTIVO_CONTRA),
        CustomRoleOption("Pasivo a Corto Plazo", AccountRole.PASIVO_CORTO_PLAZO),
        CustomRoleOption("Pasivo a Largo Plazo", AccountRole.PASIVO_LARGO_PLAZO),
        CustomRoleOption("Capital Contable", AccountRole.CAPITAL),
        CustomRoleOption("Ingresos", AccountRole.VENTAS),
        CustomRoleOption("Costos y Gastos", AccountRole.GASTOS_GENERALES)
    )

    // Normalizar texto para buscar sin importar acentos o mayúsculas.
    fun normalizeSearch(value: String): String {
        return Normalizer.normalize(
            value.trim(),
            Normalizer.Form.NFD
        )
            .replace("\\p{Mn}+".toRegex(), "")
            .uppercase()
    }

    // Filtrar el catálogo de cuentas por nombre o alias.
    fun filterTemplates(query: String): List<AccountTemplate> {
        val normalizedQuery = normalizeSearch(query)
        return AccountCatalog.templates.filter { template ->
            normalizedQuery.isBlank() ||
                (listOf(template.name) + template.aliases).any { candidate ->
                    normalizeSearch(candidate).contains(normalizedQuery)
                }
        }
    }

    // Bloquear nombres reservados cuya cifra se calcula automáticamente.
    fun isReservedResultName(name: String): Boolean {
        val normalizedName = normalizeSearch(name)
        return normalizedName.startsWith("UTILIDAD DEL EJERCICIO") ||
            normalizedName.startsWith("RESULTADO DEL EJERCICIO") ||
            normalizedName == "UTILIDAD NETA DEL EJERCICIO" ||
            normalizedName == "RESULTADO NETO DEL EJERCICIO"
    }

    // Mantener el rol específico para los cálculos contables.
    fun resolveCustomRole(
        name: String,
        classification: AccountRole
    ): AccountRole {
        val normalized = normalizeSearch(name)

        return when (classification) {
            AccountRole.VENTAS -> when {
                "PRODUCTOS FINANCIEROS" in normalized ->
                    AccountRole.PRODUCTOS_FINANCIEROS

                "OTROS PRODUCTOS" in normalized ->
                    AccountRole.OTROS_PRODUCTOS

                "DEVOLUCIONES" in normalized &&
                    "VENTAS" in normalized &&
                    "DESCUENTOS" in normalized ->
                    AccountRole.DEVOLUCIONES_DESCUENTOS_VENTAS

                "DEVOLUCIONES" in normalized &&
                    "VENTAS" in normalized ->
                    AccountRole.DEVOLUCIONES_VENTAS

                "DESCUENTOS" in normalized &&
                    "VENTAS" in normalized ->
                    AccountRole.DESCUENTOS_VENTAS

                else -> AccountRole.VENTAS
            }

            AccountRole.GASTOS_GENERALES -> when {
                "COSTO POR VENTA DE ACTIVO FIJO" in normalized ->
                    AccountRole.COSTO_VENTA_ACTIVO_FIJO

                "COSTO DE VENTAS" in normalized ->
                    AccountRole.COSTO_VENTAS_DIRECTO

                "GASTOS DE ADMINISTRACION" in normalized ||
                    "GASTO DE ADMINISTRACION" in normalized ->
                    AccountRole.GASTOS_ADMINISTRACION

                "GASTOS DE VENTA" in normalized ||
                    "GASTO DE VENTA" in normalized ->
                    AccountRole.GASTOS_VENTA

                "GASTOS FINANCIEROS" in normalized ||
                    "GASTO FINANCIERO" in normalized ->
                    AccountRole.GASTOS_FINANCIEROS

                "OTROS GASTOS" in normalized ->
                    AccountRole.OTROS_GASTOS

                "DEPRECIACION CONTABLE" in normalized ->
                    AccountRole.DEPRECIACION_CONTABLE

                "ISR DEL EJERCICIO" in normalized ||
                    "IMPUESTO SOBRE LA RENTA" in normalized ||
                    "IMPUESTOS A LA UTILIDAD" in normalized ->
                    AccountRole.IMPUESTOS_UTILIDAD

                "PTU DEL EJERCICIO" in normalized ||
                    "PARTICIPACION DE LOS TRABAJADORES" in normalized ->
                    AccountRole.GASTOS_GENERALES

                "INVENTARIO INICIAL" in normalized ->
                    AccountRole.INVENTARIO_INICIAL

                "INVENTARIO FINAL" in normalized ->
                    AccountRole.INVENTARIO_FINAL

                "DEVOLUCIONES" in normalized &&
                    "COMPRAS" in normalized ->
                    AccountRole.DEVOLUCIONES_COMPRAS

                "DESCUENTOS" in normalized &&
                    "COMPRAS" in normalized ->
                    AccountRole.DESCUENTOS_COMPRAS

                "GASTOS DE COMPRA" in normalized ->
                    AccountRole.GASTOS_COMPRA

                "COMPRAS" in normalized ->
                    AccountRole.COMPRAS

                else -> AccountRole.GASTOS_GENERALES
            }

            else -> classification
        }
    }
}
