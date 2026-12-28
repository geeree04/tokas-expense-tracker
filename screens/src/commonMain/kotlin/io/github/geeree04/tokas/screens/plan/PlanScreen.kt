package io.github.geeree04.tokas.screens.plan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.geeree04.tokas.engine.GoalCheck
import io.github.geeree04.tokas.engine.Money
import io.github.geeree04.tokas.engine.RegularBill
import io.github.geeree04.tokas.engine.sky.Sky
import io.github.geeree04.tokas.screens.look.Icons
import io.github.geeree04.tokas.screens.look.LocalTokasColors
import io.github.geeree04.tokas.screens.look.NightSky
import io.github.geeree04.tokas.screens.look.isNight
import io.github.geeree04.tokas.screens.parts.Card
import io.github.geeree04.tokas.screens.parts.CardTitle
import io.github.geeree04.tokas.screens.parts.RoundButton
import io.github.geeree04.tokas.screens.parts.SwitchRow
import io.github.geeree04.tokas.screens.parts.TwoColumns
import io.github.geeree04.tokas.screens.parts.dayLabel
import io.github.geeree04.tokas.screens.parts.icon
import io.github.geeree04.tokas.screens.parts.label
import io.github.geeree04.tokas.screens.parts.ordinal
import io.github.geeree04.tokas.screens.parts.screenWidth
import java.time.LocalDate

/** @param possible false when the phone has no screen lock that ToKas could use */
internal class LockChoice(
    val wanted: Boolean,
    val possible: Boolean,
    val onChange: (Boolean) -> Unit,
)

/** The goal, the regular bills, the wallet, the statement, the notifications and the lock. */
@Composable
internal fun PlanScreen(
    goal: GoalCheck?,
    bills: List<RegularBill>,
    /** What should be in the wallet; null before the first count. */
    cash: Money?,
    today: LocalDate,
    sky: Sky,
    onGoal: () -> Unit,
    onBill: (RegularBill?) -> Unit,
    onCount: () -> Unit,
    onAtm: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    lock: LockChoice? = null,
    onStatement: (() -> Unit)? = null,
    watchedApps: Int = 0,
    /** Null where there are no notifications to read, as on Windows. */
    onNotices: (() -> Unit)? = null,
    message: @Composable () -> Unit = {},
) {
    val colors = LocalTokasColors.current
    Box(modifier.fillMaxSize().background(colors.background), Alignment.TopCenter) {
        if (isNight(sky)) NightSky(Modifier.fillMaxSize())
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.widthIn(max = screenWidth()).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundButton(
                    Icons.CaretLeft, "Back", onClose, background = colors.card, tint = colors.ink,
                )
                Text("Plan", color = colors.ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
            TwoColumns(
                first = {
                    Card { Goal(goal, onGoal) }
                    Card { Bills(bills, today, onBill) }
                },
                second = {
                    Card { Wallet(cash, onCount, onAtm) }
                    if (onStatement != null) Card { BankStatement(onStatement) }
                    if (onNotices != null) Card { Notices(watchedApps, onNotices) }
                    if (lock != null) Card { Lock(lock) }
                },
            )
        }
        Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding()) { message() }
    }
}

@Composable
private fun Goal(goal: GoalCheck?, onGoal: () -> Unit) {
    CardTitle("Monthly goal")
    if (goal == null) {
        Explanation("Choose how much you want to keep each month. ToKas warns you before you spend it.")
    } else {
        GoalWords(goal, Modifier.padding(top = 6.dp))
    }
    ActionRow(Icons.Target, if (goal == null) "Set a goal" else "Change the goal", onGoal)
}

@Composable
private fun Bills(bills: List<RegularBill>, today: LocalDate, onBill: (RegularBill?) -> Unit) {
    val colors = LocalTokasColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        CardTitle("Regular bills", Modifier.weight(1f))
        if (bills.isNotEmpty()) {
            val total = bills.fold(Money.ZERO) { sum, bill -> sum.plus(bill.amount) }
            Text(
                "${total.format()} a month",
                color = colors.quietInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            )
        }
    }
    if (bills.isEmpty()) {
        Explanation("Rent, internet, phone: write them down once, and they add themselves every month.")
    }
    for (bill in bills.sortedWith(compareBy({ it.dayOfMonth }, { it.name }))) {
        BillRow(bill, today, onClick = { onBill(bill) })
    }
    ActionRow(Icons.Plus, "Add a bill", onClick = { onBill(null) })
}

@Composable
private fun BillRow(bill: RegularBill, today: LocalDate, onClick: () -> Unit) {
    val colors = LocalTokasColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(colors.chip),
            contentAlignment = Alignment.Center,
        ) {
            Icon(bill.category.icon, contentDescription = null, Modifier.size(18.dp), colors.onChip)
        }
        Column(Modifier.weight(1f)) {
            Text(
                bill.name,
                color = colors.ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val next = bill.next(today)
            Text(
                "Every ${ordinal(bill.dayOfMonth)}, next " +
                    if (next == today) "today" else dayLabel(next, today),
                color = colors.quietInk,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            bill.amount.format(),
            color = colors.ink,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun Wallet(cash: Money?, onCount: () -> Unit, onAtm: () -> Unit) {
    val colors = LocalTokasColors.current
    CardTitle("Your wallet")
    when {
        cash == null -> Explanation(
            "Count your cash once. ToKas then knows what should be in your wallet, so you notice " +
                "what you forgot to write down.",
        )
        cash.isNegative -> Explanation(
            "You paid ${Money.ZERO.minus(cash).format()} more in cash than was there. " +
                "Did you go to the ATM?",
        )
        else -> {
            Text(cash.format(), color = colors.ink, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Explanation("should be there now")
        }
    }
    ActionRow(Icons.Wallet, "Count my cash", onCount)
    ActionRow(Icons.ArrowDown, "I took cash from the ATM", onAtm)
}

@Composable
private fun BankStatement(onStatement: () -> Unit) {
    CardTitle("Bank statement")
    Explanation("Choose the PDF from your bank. ToKas checks its sums and finds what is missing here.")
    ActionRow(Icons.FileText, "Choose a statement", onStatement)
}

@Composable
private fun Notices(watchedApps: Int, onNotices: () -> Unit) {
    CardTitle("Payment notifications")
    Explanation(
        when (watchedApps) {
            0 -> "ToKas can read them from the apps you pick, so you do not have to type."
            1 -> "ToKas reads them from 1 app."
            else -> "ToKas reads them from $watchedApps apps."
        },
    )
    ActionRow(Icons.Bell, "Pick the apps", onNotices)
}

@Composable
private fun Lock(lock: LockChoice) {
    CardTitle("Lock")
    if (!lock.possible) {
        Explanation(
            "Your phone has no screen lock. Turn one on in the phone's settings, and ToKas asks " +
                "for it too.",
        )
        return
    }
    SwitchRow("Ask for my fingerprint or PIN", lock.wanted, lock.onChange)
}

@Composable
private fun Explanation(text: String) {
    Text(
        text,
        Modifier.padding(top = 4.dp, bottom = 4.dp),
        color = LocalTokasColors.current.quietInk,
        fontSize = 15.sp,
    )
}

@Composable
private fun ActionRow(icon: ImageVector, text: String, onClick: () -> Unit) {
    val colors = LocalTokasColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, Modifier.size(20.dp), colors.selected)
        Text(text, color = colors.selected, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

/** The state of the goal in one sentence. The words say it, the colour only repeats it. */
@Composable
internal fun GoalWords(check: GoalCheck, modifier: Modifier = Modifier) {
    val colors = LocalTokasColors.current
    val warning = check.state == GoalCheck.State.CLOSE || check.state == GoalCheck.State.MISSED
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (warning) colors.chip else colors.line),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Target, contentDescription = null, Modifier.size(20.dp),
                if (warning) colors.onChip else colors.selected,
            )
        }
        Column {
            Text(
                goalTitle(check), color = colors.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold,
            )
            Text(goalDetails(check), color = colors.quietInk, fontSize = 14.sp)
        }
    }
}

internal fun goalTitle(check: GoalCheck): String = when (check.state!!) {
    GoalCheck.State.WAITING -> "Keep ${check.goal.format()} this month"
    GoalCheck.State.ON_TRACK -> "On track to keep ${check.goal.format()}"
    GoalCheck.State.CLOSE -> "Only ${check.room.format()} more to spend"
    GoalCheck.State.MISSED -> "${Money.ZERO.minus(check.room).format()} over your goal"
}

internal fun goalDetails(check: GoalCheck): String {
    val bills = check.billsToCome.takeIf { it.cents > 0 }
        ?.let { ", with ${it.format()} of bills still to come" }.orEmpty()
    return when (check.state!!) {
        GoalCheck.State.WAITING -> "Add your salary to see how you are doing."
        GoalCheck.State.ON_TRACK -> "You can still spend ${check.room.format()}$bills."
        GoalCheck.State.CLOSE -> "After that you keep less than ${check.goal.format()}$bills."
        GoalCheck.State.MISSED -> "You wanted to keep ${check.goal.format()}$bills."
    }
}
