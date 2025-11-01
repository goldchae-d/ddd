// app/src/main/java/com/example/camerax_mlkit/StoreSelectRouterActivity.kt
package com.example.camerax_mlkit

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

/**
 * 결제 플로우 단일 진입점(알림/QR 공통).
 * - 짧은 폴링으로 후보를 모아 2개 이상 모이거나 타임아웃 시 선택 다이얼로그 표시
 * - 리스트 맨 아래에 "📷 카메라 사용하기" 항목 추가 → 선택 시 우리 앱의 일반카메라 모드로 전환
 */
class StoreSelectRouterActivity : AppCompatActivity() {

    private val DEADLINE_MS = 2_500L      // 최대 대기 시간
    private val TICK_MS = 250L            // 폴링 간격
    private val handler = Handler(Looper.getMainLooper())
    private var startAt = 0L
    private var finished = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startAt = android.os.SystemClock.uptimeMillis()
        tick()
    }

    private fun tick() {
        if (finished) return

        val cands = TriggerGate.getUiCandidatesForStoreSelection()
        Log.d("StoreSelectRouter", "snapshot=" + cands.joinToString { it.storeName })

        val enough = cands.size >= 2
        val timeout = (android.os.SystemClock.uptimeMillis() - startAt) >= DEADLINE_MS

        if (enough || timeout) {
            finished = true

            if (cands.isEmpty()) {
                Toast.makeText(this, "주변 매장을 찾지 못했습니다.", Toast.LENGTH_SHORT).show()
                finish()
                return
            }

            // 후보 배열
            val names = ArrayList(cands.map { it.storeName })
            val locs  = ArrayList(cands.map { it.locationId })

            // 🔹 맨 아래에 "카메라 사용하기" 추가 (우리 앱의 plainCamera 모드로 전환)
            names.add("📷 카메라 사용하기")
            locs.add("__camera__")  // 구분 토큰

            // 선택 다이얼로그 표시
            android.app.AlertDialog.Builder(this)
                .setTitle("결제하실 매장을 선택하세요")
                .setItems(names.toTypedArray()) { _, which ->
                    val chosenName = names[which]
                    val chosenLoc  = locs[which]

                    if (chosenLoc == "__camera__") {
                        // ▶ 외부 카메라로 가지 않고, 우리 앱의 일반카메라 모드 실행
                        openPlainCamera()
                        finish()
                    } else {
                        // 선택된 매장만 PaymentPromptActivity로 전달
                        startActivity(Intent(this, PaymentPromptActivity::class.java).apply {
                            putExtra(
                                PaymentPromptActivity.EXTRA_TRIGGER,
                                intent.getStringExtra(PaymentPromptActivity.EXTRA_TRIGGER) ?: "USER"
                            )
                            putExtra("geo", intent.getBooleanExtra("geo", false))
                            putExtra("beacon", intent.getBooleanExtra("beacon", false))
                            putExtra("wifi", intent.getBooleanExtra("wifi", false))
                            putExtra("fenceId", intent.getStringExtra("fenceId") ?: "unknown")

                            putStringArrayListExtra(
                                "extra_store_names",
                                arrayListOf(chosenName)
                            )
                            putStringArrayListExtra(
                                "extra_locations",
                                arrayListOf(chosenLoc)
                            )
                            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        })
                        finish()
                    }
                }
                .setCancelable(true)
                .show()

        } else {
            handler.postDelayed({ tick() }, TICK_MS)
        }
    }

    /** 우리 앱의 CameraX 화면을 '일반카메라 모드'로 진입 */
    private fun openPlainCamera() {
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra("plainCamera", true)   // MainActivity에서 이 플래그로 QR 인식/결제 로직 비활성화
        )
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
