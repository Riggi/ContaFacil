package com.upiicsa.contafacil.ui.dialogs

import android.content.Context
import android.content.res.ColorStateList
import androidx.annotation.ColorRes
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import com.upiicsa.contafacil.R

object DialogStyling {

    // Aplicar colores consistentes a los botones de todos los diálogos.
    fun applyButtonColors(
        context: Context,
        dialog: AlertDialog,
        @ColorRes positiveBackground: Int = R.color.dialog_confirm_background
    ) {
        // BOTON CANCELAR
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.apply {
            setTextColor(ContextCompat.getColor(context, R.color.dialog_cancel_text))
            backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(context, R.color.dialog_cancel_background)
            )
            isAllCaps = false
        }

        // BOTON CONFIRMAR
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.apply {
            setTextColor(ContextCompat.getColor(context, R.color.dialog_confirm_text))
            backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(context, positiveBackground)
            )
            isAllCaps = false
        }

        // BOTON NEUTRAL, SI EXISTE
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL)?.apply {
            setTextColor(ContextCompat.getColor(context, R.color.dialog_cancel_text))
            backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(context, R.color.dialog_cancel_background)
            )
            isAllCaps = false
        }
    }
}
