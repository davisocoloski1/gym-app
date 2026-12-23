package com.davi.gymapp.execution.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import com.davi.gymapp.MainActivity
import com.davi.gymapp.R
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Clock
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class WorkoutNotificationTarget(
    val action: String,
    val text: String,
    val label: String,
    val exerciseId: String? = null,
    val token: String? = null,
    val proofKind: ProofKind? = null,
)

fun WorkoutSession.notificationTarget(): WorkoutNotificationTarget {
    if (workout.warmup != null && warmup == null && !hasStrengthResults && cardio == null) {
        return WorkoutNotificationTarget("warmup", "Aquecimento", "Registrar aquecimento")
    }
    if (cardio == null && activeExercise != null) {
        val exercise = requireNotNull(activeExercise)
        val series = sets[exercise.id].orEmpty().size + 1
        return WorkoutNotificationTarget(
            "set",
            "${exercise.exercise.name} • Série $series",
            "Registrar série",
            exercise.id,
            series.toString(),
        )
    }
    if (workout.cardio != null && !cardioGoalAccepted && strengthGoalAccepted) {
        return WorkoutNotificationTarget("cardio", "Cardio final", "Registrar cardio", token = cardio.toString())
    }
    val proof =
        requiredProofs
            .sortedBy { (kind, id) ->
                when (kind) {
                    ProofKind.Exercise -> workout.exercises.first { it.id == id }.position
                    ProofKind.Cardio -> Int.MAX_VALUE - 1
                    ProofKind.Gym -> Int.MAX_VALUE
                }
            }.firstOrNull { (kind, id) -> canCapture(kind, id) }
    if (proof != null) {
        return WorkoutNotificationTarget(
            "photo",
            "Comprovação fotográfica pendente",
            "Tirar foto",
            proof.second,
            photoCount(proof.first, proof.second).toString(),
            proof.first,
        )
    }
    val text =
        when {
            !physicalComplete -> "Metas do treino pendentes"
            !proofsComplete -> "Comprovação fotográfica pendente"
            else -> "Aguardando finalização"
        }
    return WorkoutNotificationTarget("open", text, "Abrir treino")
}

data class WorkoutNotificationRequest(
    val accountId: String,
    val sessionId: String,
    val action: String,
    val exerciseId: String?,
    val token: String?,
    val proofKind: String?,
) {
    fun matches(session: WorkoutSession): Boolean = session.accountId == accountId && session.id == sessionId

    fun matchesTarget(session: WorkoutSession): Boolean {
        val target = session.notificationTarget()
        return matches(session) &&
            action == target.action &&
            exerciseId == target.exerciseId &&
            token == target.token &&
            proofKind == target.proofKind?.name
    }

    companion object {
        const val ACTION = "com.davi.gymapp.OPEN_WORKOUT"

        fun from(intent: Intent?): WorkoutNotificationRequest? {
            if (intent?.action != ACTION) return null
            return WorkoutNotificationRequest(
                intent.getStringExtra("account") ?: return null,
                intent.getStringExtra("session") ?: return null,
                intent.getStringExtra("operation") ?: return null,
                intent.getStringExtra("exercise"),
                intent.getStringExtra("token"),
                intent.getStringExtra("proof"),
            )
        }
    }
}

@Singleton
class WorkoutNotification
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val clock: Clock,
    ) {
        private val manager = requireNotNull(context.getSystemService(NotificationManager::class.java))

        fun show(session: WorkoutSession?) {
            if (session == null || session.finishedAt != null) {
                manager.cancel(ID)
                return
            }
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Treino em andamento", NotificationManager.IMPORTANCE_LOW).apply {
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                },
            )
            if (!manager.areNotificationsEnabled()) return
            val rest = session.rest?.takeIf { !it.finished && it.remainingAt(clock.millis()) > 0 }
            val target = session.notificationTarget()
            val builder =
                NotificationCompat
                    .Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_stat_workout)
                    .setContentTitle("Treino em andamento")
                    .setContentIntent(open(session, WorkoutNotificationTarget("open", "", "")))
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .setShowWhen(false)
            if (Build.VERSION.SDK_INT >= 36) {
                builder.setRequestPromotedOngoing(true)
            }
            if (rest != null) {
                val running = rest.deadlineMillis != null
                val seconds = (rest.remainingAt(clock.millis()) + 999) / 1000
                val duration = String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
                builder.setContentText(if (running) "Descanso ativo" else "Descanso pausado • $duration")
                if (running) {
                    builder
                        .setWhen(
                            requireNotNull(rest.deadlineMillis),
                        ).setShowWhen(true)
                        .setUsesChronometer(true)
                        .setChronometerCountDown(true)
                }
                builder.addAction(0, if (running) "Pausar" else "Retomar", restAction(session, rest, if (running) "pause" else "resume"))
                builder.addAction(0, "Pular", restAction(session, rest, "skip"))
                builder.addAction(0, "Reiniciar", restAction(session, rest, "restart"))
            } else {
                builder.setContentText(target.text)
                builder.addAction(0, target.label, open(session, target))
            }
            try {
                manager.notify(ID, builder.build())
            } catch (_: SecurityException) {
            }
        }

        private fun open(
            session: WorkoutSession,
            target: WorkoutNotificationTarget,
        ): PendingIntent {
            val intent =
                Intent(context, MainActivity::class.java).apply {
                    action = WorkoutNotificationRequest.ACTION
                    data =
                        Uri
                            .Builder()
                            .scheme("gymapp")
                            .authority("workout")
                            .appendPath(session.id)
                            .appendPath(target.action)
                            .appendPath(target.exerciseId.orEmpty())
                            .appendPath(target.token.orEmpty())
                            .appendPath(target.proofKind?.name.orEmpty())
                            .build()
                    addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra("account", session.accountId)
                    putExtra("session", session.id)
                    putExtra("operation", target.action)
                    putExtra("exercise", target.exerciseId)
                    putExtra("token", target.token)
                    putExtra("proof", target.proofKind?.name)
                }
            return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }

        private fun restAction(
            session: WorkoutSession,
            rest: RestTimer,
            operation: String,
        ): PendingIntent {
            val intent =
                Intent(context, WorkoutNotificationReceiver::class.java).apply {
                    data = Uri.parse("gymapp://workout/${session.id}/${rest.id}/$operation")
                    putExtra("account", session.accountId)
                    putExtra("session", session.id)
                    putExtra("timer", rest.id)
                    putExtra("operation", operation)
                }
            return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }

        companion object {
            private const val ID = 302
            private const val CHANNEL = "workout_in_progress"
        }
    }

@AndroidEntryPoint
class WorkoutNotificationReceiver : BroadcastReceiver() {
    @Inject lateinit var repository: ExecutionRepository

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                repository.notificationRestAction(
                    intent.getStringExtra("account") ?: return@launch,
                    intent.getStringExtra("session") ?: return@launch,
                    intent.getStringExtra("timer") ?: return@launch,
                    intent.getStringExtra("operation") ?: return@launch,
                )
            } finally {
                pending.finish()
            }
        }
    }
}
