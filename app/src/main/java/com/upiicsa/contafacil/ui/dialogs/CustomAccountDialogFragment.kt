package com.upiicsa.contafacil.ui.dialogs

import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.setFragmentResult
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.upiicsa.contafacil.Money
import com.upiicsa.contafacil.R
import com.upiicsa.contafacil.domain.AccountCatalogSearch

class CustomAccountDialogFragment : DialogFragment() {

    private var nameInput: TextInputEditText? = null
    private var amountInput: TextInputEditText? = null
    private var roleSpinner: Spinner? = null

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val context = requireContext()
        val options = AccountCatalogSearch.customRoleOptions

        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }

        val inputTextColor = ContextCompat.getColor(context, R.color.input_text)
        val inputHintColor = ContextCompat.getColor(context, R.color.input_hint)
        val inputBackgroundColor = ContextCompat.getColor(context, R.color.input_background)
        val strokeColor = ContextCompat.getColor(context, R.color.input_stroke_normal)

        // CAMPO DEL NOMBRE.
        val nameLayout = TextInputLayout(context).apply {
            hint = "Nombre de la cuenta"
            boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
            setBoxBackgroundColor(inputBackgroundColor)
            setDefaultHintTextColor(ColorStateList.valueOf(inputHintColor))
            setBoxStrokeColor(strokeColor)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val etName = TextInputEditText(context).apply {
            maxLines = 1
            setTextColor(inputTextColor)
            setHintTextColor(inputHintColor)
            filters = arrayOf(InputFilter.LengthFilter(80))
            savedInstanceState?.getString(STATE_NAME)?.let { setText(it) }
        }
        nameInput = etName
        nameLayout.addView(etName)
        content.addView(nameLayout)

        // CAMPO DEL IMPORTE.
        val amountLayout = TextInputLayout(context).apply {
            hint = "Importe (MXN)"
            boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
            setBoxBackgroundColor(inputBackgroundColor)
            setDefaultHintTextColor(ColorStateList.valueOf(inputHintColor))
            setBoxStrokeColor(strokeColor)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10)
            }
        }

        val etAmount = TextInputEditText(context).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setTextColor(inputTextColor)
            setHintTextColor(inputHintColor)
            filters = arrayOf(InputFilter.LengthFilter(18))
            maxLines = 1
            savedInstanceState?.getString(STATE_AMOUNT)?.let { setText(it) }
        }
        amountInput = etAmount
        amountLayout.addView(etAmount)
        content.addView(amountLayout)

        // TÍTULO DE LA CLASIFICACIÓN.
        val roleTitle = TextView(context).apply {
            text = "Clasificación contable"
            textSize = 13f
            setTextColor(Color.parseColor("#23384D"))
            setPadding(0, dp(14), 0, dp(3))
        }
        content.addView(roleTitle)

        // SELECTOR DE CLASIFICACIÓN.
        val spinner = Spinner(context).apply {
            val roleAdapter = ArrayAdapter(
                context,
                android.R.layout.simple_spinner_item,
                options.map { it.label }
            )
            roleAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            adapter = roleAdapter
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(48)
            )
            savedInstanceState?.getInt(STATE_ROLE_POS, 0)?.let { pos ->
                if (pos in options.indices) setSelection(pos)
            }
        }
        roleSpinner = spinner
        content.addView(spinner)

        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle("Agregar cuenta personalizada")
            .setMessage(
                "Elige la clasificación correcta para que el importe se incluya en el estado adecuado."
            )
            .setView(content)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Agregar", null)
            .create()

        dialog.setOnShowListener {
            // Cancelar claro y Agregar turquesa.
            DialogStyling.applyButtonColors(context, dialog, R.color.teal)

            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                nameLayout.error = null
                amountLayout.error = null

                val name = etName.text?.toString()?.trim().orEmpty()
                val amount = Money.parseToCents(etAmount.text?.toString().orEmpty())

                if (name.isBlank()) {
                    nameLayout.error = "Escribe el nombre de la cuenta."
                    return@setOnClickListener
                }

                if (amount == null) {
                    amountLayout.error =
                        "Ingresa un importe mayor que cero con máximo dos decimales."
                    return@setOnClickListener
                }

                val option = options.getOrNull(spinner.selectedItemPosition)
                if (option == null) {
                    Snackbar.make(
                        content,
                        "Selecciona una clasificación.",
                        Snackbar.LENGTH_SHORT
                    ).show()
                    return@setOnClickListener
                }

                if (AccountCatalogSearch.isReservedResultName(name)) {
                    nameLayout.error =
                        "La utilidad o pérdida del ejercicio se calcula automáticamente."
                    return@setOnClickListener
                }

                setFragmentResult(
                    REQUEST_KEY,
                    bundleOf(
                        RESULT_NAME to name,
                        RESULT_AMOUNT_CENTS to amount,
                        RESULT_ROLE_NAME to option.role.name
                    )
                )
                dismiss()
            }
        }

        return dialog
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_NAME, nameInput?.text?.toString().orEmpty())
        outState.putString(STATE_AMOUNT, amountInput?.text?.toString().orEmpty())
        outState.putInt(STATE_ROLE_POS, roleSpinner?.selectedItemPosition ?: 0)
    }

    override fun onDestroyView() {
        nameInput = null
        amountInput = null
        roleSpinner = null
        super.onDestroyView()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    companion object {
        const val TAG = "CustomAccountDialogFragment"
        const val REQUEST_KEY = "request_custom_account"
        const val RESULT_NAME = "result_name"
        const val RESULT_AMOUNT_CENTS = "result_amount_cents"
        const val RESULT_ROLE_NAME = "result_role_name"

        private const val STATE_NAME = "state_name"
        private const val STATE_AMOUNT = "state_amount"
        private const val STATE_ROLE_POS = "state_role_pos"

        fun newInstance(): CustomAccountDialogFragment = CustomAccountDialogFragment()
    }
}
