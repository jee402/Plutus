package com.pennywiseai.tracker.presentation.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.intelligence.PaymentDirection
import com.pennywiseai.tracker.data.intelligence.PaymentNotificationReader
import com.pennywiseai.tracker.data.repository.BankNotificationRepository
import com.pennywiseai.tracker.navigation.AddTransaction
import com.pennywiseai.tracker.ui.components.PennyWiseFormSheet
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.utils.AppDates
import com.pennywiseai.tracker.utils.CurrencyFormatter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId
import javax.inject.Inject

@HiltViewModel
class PaymentReviewViewModel @Inject constructor(
    private val repository: BankNotificationRepository
) : ViewModel() {
    val pending = repository.observePaymentReviews()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun dismiss(id: Long) {
        viewModelScope.launch { repository.dismissPaymentReview(id) }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PaymentReviewDialog(
    viewModel: PaymentReviewViewModel,
    onDismiss: () -> Unit,
    onAdd: (AddTransaction) -> Unit
) {
    val pending by viewModel.pending.collectAsStateWithLifecycle()
    PennyWiseFormSheet(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.plutus_payment_review_title),
        subtitle = stringResource(R.string.plutus_payment_review_warning),
        actions = {
            Button(onClick = { dismiss() }, modifier = Modifier.fillMaxWidth(), shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.settings_tracked_apps_done))
            }
        }
    ) {
        if (pending.isEmpty()) {
            Text(stringResource(R.string.plutus_payment_review_empty))
        } else {
            LazyColumn(
                modifier = Modifier.heightIn(max = Dimensions.Component.dialogListMaxHeight),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                items(pending, key = { it.id }) { row ->
                    val evidence = PaymentNotificationReader.read(
                        row.packageName, row.messageBody,
                        row.postedAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
                        row.messageHash
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        val appName = stringResource(
                            if (row.packageName == PaymentNotificationReader.KOTAK) R.string.plutus_kotak_detection
                            else R.string.plutus_gpay_detection
                        )
                        Text(appName, style = MaterialTheme.typography.titleSmall)
                        Text(row.postedAt.format(AppDates.dateTimeFormatter()), style = MaterialTheme.typography.bodySmall)
                        Text(CurrencyFormatter.maskAmountsIn(row.messageBody), style = MaterialTheme.typography.bodyMedium)
                        if (evidence != null) {
                            val amount = CurrencyFormatter.formatCurrency(evidence.amount, evidence.currency)
                            Text(
                                stringResource(
                                    if (evidence.direction == PaymentDirection.CREDIT) R.string.plutus_payment_received
                                    else R.string.plutus_payment_sent,
                                    amount
                                ),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            TextButton(onClick = { viewModel.dismiss(row.id) }, shapes = ButtonDefaults.shapes()) {
                                Text(stringResource(R.string.plutus_payment_dismiss))
                            }
                            if (evidence != null) {
                                TextButton(
                                    onClick = {
                                        onAdd(
                                            AddTransaction(
                                                amount = evidence.amount.toPlainString(),
                                                merchant = evidence.counterparty,
                                                bankName = evidence.bank,
                                                accountLast4 = evidence.accountLastFour,
                                                currency = evidence.currency,
                                                type = if (evidence.direction == PaymentDirection.CREDIT) "INCOME" else "EXPENSE",
                                                dateTime = row.postedAt.toString()
                                            )
                                        )
                                    },
                                    shapes = ButtonDefaults.shapes()
                                ) {
                                    Text(stringResource(R.string.plutus_payment_add_missing))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
