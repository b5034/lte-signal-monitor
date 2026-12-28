package com.example.ltesignalmonitor.data

import android.Manifest
import android.annotation.SuppressLint
import androidx.annotation.RequiresApi
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.telephony.AccessNetworkConstants
import android.telephony.CellIdentityLte
import android.telephony.CellIdentityNr
import android.telephony.CellInfo
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellSignalStrengthLte
import android.telephony.CellSignalStrengthNr
import android.telephony.NetworkRegistrationInfo
import android.telephony.SignalStrength
import android.telephony.SubscriptionManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyDisplayInfo
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.example.ltesignalmonitor.model.CellularConnectionMode
import com.example.ltesignalmonitor.model.LteSignalSnapshot
import com.example.ltesignalmonitor.model.NeighborCellInfo
import com.example.ltesignalmonitor.model.NrSignalData
import com.example.ltesignalmonitor.model.SignalQualityRank
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume

/**
 * Android の TelephonyManager から 4G (LTE) および 5G (NSA / SA) の
 * 周波数・EARFCN / NR-ARFCN・RSRP・RSRQ・SINR を取得するリポジトリ。
 *
 * - Android 10 (API 29) 以降: requestCellInfoUpdate() + CellInfoNr / CellSignalStrengthNr
 * - Android 12 (API 31) 以降: TelephonyCallback (SignalStrengths / CellInfo / DisplayInfo)
 *   により 5G NSA (EN-DC) と 5G SA を高精度に判別
 * - Android 8-9 (API 26-28): 4G LTE の定期ポーリングで取得
 */
class LteSignalRepository(private val context: Context) {

    private val baseTelephonyManager: TelephonyManager? =
        context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager

    private val locationManager: LocationManager? =
        context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    private val latestOverrideNetworkType = AtomicInteger(OVERRIDE_NONE)

    fun hasFineLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    fun hasPhoneStatePermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

    fun hasRequiredPermissions(): Boolean =
        hasFineLocationPermission() && hasPhoneStatePermission()

    fun isLocationServiceEnabled(): Boolean {
        val manager = locationManager ?: return false
        return LocationManagerCompat.isLocationEnabled(manager)
    }

    /**
     * 指定間隔（ミリ秒）で 4G / 5G 電波スナップショットを流す Flow。
     * フォアグラウンド収集を前提とし、キャンセル時に TelephonyCallback を確実に解除する。
     */
    @SuppressLint("MissingPermission")
    fun observeLteSignal(intervalMillis: Long): Flow<LteSignalSnapshot> = callbackFlow {
        val tm = activeDataTelephonyManager()
        if (tm == null) {
            trySend(
                unavailableSnapshot(
                    networkTypeLabel = "非対応端末",
                    statusNote = "この端末では携帯電話モデム（TelephonyManager）を利用できません。"
                )
            )
            awaitClose { }
            return@callbackFlow
        }

        if (!hasRequiredPermissions()) {
            trySend(
                unavailableSnapshot(
                    networkTypeLabel = "権限未許可",
                    statusNote = "位置情報および電話の状態の権限を許可してください。"
                )
            )
            awaitClose { }
            return@callbackFlow
        }

        val executor = ContextCompat.getMainExecutor(context)
        val latestCellList = AtomicReference<List<CellInfo>>(emptyList())
        val latestSignalStrength = AtomicReference<SignalStrength?>(null)

        fun emitSnapshot() {
            val snapshot = try {
                buildSnapshot(
                    tm = tm,
                    cells = latestCellList.get(),
                    fallbackSignalStrength = latestSignalStrength.get(),
                    overrideNetworkType = latestOverrideNetworkType.get()
                )
            } catch (_: Exception) {
                unavailableSnapshot(
                    networkTypeLabel = "通信サービス準備中",
                    statusNote = "通信サービスが一時的に利用できません（機内モード切替・モデム再起動直後など）。自動で再試行します。"
                )
            }
            trySend(snapshot)
        }

        fun requestFreshUpdate() {
            if (!hasRequiredPermissions()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    tm.requestCellInfoUpdate(
                        executor,
                        object : TelephonyManager.CellInfoCallback() {
                            override fun onCellInfo(cellInfo: MutableList<CellInfo>) {
                                latestCellList.set(cellInfo)
                                emitSnapshot()
                            }

                            override fun onError(errorCode: Int, detail: Throwable?) {
                                latestCellList.set(safeGetAllCellInfo(tm))
                                emitSnapshot()
                            }
                        }
                    )
                } catch (_: Exception) {
                    // SecurityException / IllegalStateException("Telephony is null") 等。キャッシュ値で継続する
                    emitSnapshot()
                }
            } else {
                latestCellList.set(safeGetAllCellInfo(tm))
                emitSnapshot()
            }
        }

        var telephonyCallback: TelephonyCallback? = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val callback = object : TelephonyCallback(),
                TelephonyCallback.SignalStrengthsListener,
                TelephonyCallback.CellInfoListener,
                TelephonyCallback.DisplayInfoListener {
                override fun onSignalStrengthsChanged(signalStrength: SignalStrength) {
                    latestSignalStrength.set(signalStrength)
                    emitSnapshot()
                }

                override fun onCellInfoChanged(cellInfo: MutableList<CellInfo>) {
                    latestCellList.set(cellInfo)
                    emitSnapshot()
                }

                override fun onDisplayInfoChanged(telephonyDisplayInfo: TelephonyDisplayInfo) {
                    latestOverrideNetworkType.set(telephonyDisplayInfo.overrideNetworkType)
                    emitSnapshot()
                }
            }
            try {
                tm.registerTelephonyCallback(executor, callback)
                telephonyCallback = callback
            } catch (_: Exception) {
                // 権限不足や端末制限時はポーリング側でハンドリング
            }
        }

        latestCellList.set(safeGetAllCellInfo(tm))
        latestSignalStrength.set(safeGetSignalStrength(tm))
        if (latestCellList.get().isNotEmpty() || latestSignalStrength.get() != null) {
            emitSnapshot()
        } else {
            requestFreshUpdate()
        }

        val pollingJob = launch {
            while (isActive) {
                delay(intervalMillis.coerceAtLeast(MIN_POLL_INTERVAL_MILLIS))
                requestFreshUpdate()
            }
        }

        awaitClose {
            pollingJob.cancel()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && telephonyCallback != null) {
                try {
                    tm.unregisterTelephonyCallback(telephonyCallback)
                } catch (_: Exception) {
                    // ignore
                }
            }
        }
    }

    /**
     * 手動リフレッシュ用に単発スナップショットを取得する。
     * Android 10 (API 29) 以降は requestCellInfoUpdate で最新モデム値を取得し、タイムアウト時はキャッシュへフォールバックする。
     */
    @SuppressLint("MissingPermission")
    suspend fun captureSnapshotNow(): LteSignalSnapshot {
        val tm = activeDataTelephonyManager()
            ?: return unavailableSnapshot(
                networkTypeLabel = "非対応端末",
                statusNote = "TelephonyManager を利用できません。"
            )
        if (!hasRequiredPermissions()) {
            return unavailableSnapshot(
                networkTypeLabel = "権限未許可",
                statusNote = "位置情報および電話の状態の権限を許可してください。"
            )
        }
        val cells = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            withTimeoutOrNull(2000L) {
                suspendCancellableCoroutine { cont ->
                    try {
                        tm.requestCellInfoUpdate(
                            ContextCompat.getMainExecutor(context),
                            object : TelephonyManager.CellInfoCallback() {
                                override fun onCellInfo(cellInfo: MutableList<CellInfo>) {
                                    if (cont.isActive) cont.resume(cellInfo)
                                }

                                override fun onError(errorCode: Int, detail: Throwable?) {
                                    if (cont.isActive) cont.resume(safeGetAllCellInfo(tm))
                                }
                            }
                        )
                    } catch (_: Exception) {
                        if (cont.isActive) cont.resume(safeGetAllCellInfo(tm))
                    }
                }
            } ?: safeGetAllCellInfo(tm)
        } else {
            safeGetAllCellInfo(tm)
        }
        val signalStrength = safeGetSignalStrength(tm)
        return buildSnapshotSafely(tm, cells, signalStrength)
    }

    private fun buildSnapshotSafely(
        tm: TelephonyManager,
        cells: List<CellInfo>,
        signalStrength: SignalStrength?
    ): LteSignalSnapshot = try {
        buildSnapshot(tm, cells, signalStrength, latestOverrideNetworkType.get())
    } catch (_: Exception) {
        unavailableSnapshot(
            networkTypeLabel = "通信サービス準備中",
            statusNote = "通信サービスが一時的に利用できません。しばらくしてから再度お試しください。"
        )
    }

    private fun activeDataTelephonyManager(): TelephonyManager? {
        val base = baseTelephonyManager ?: return null
        val dataSubId = runCatching {
            SubscriptionManager.getDefaultDataSubscriptionId()
        }.getOrDefault(SubscriptionManager.INVALID_SUBSCRIPTION_ID)
        return if (dataSubId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            runCatching { base.createForSubscriptionId(dataSubId) }.getOrDefault(base)
        } else {
            base
        }
    }

    @SuppressLint("MissingPermission")
    private fun safeGetAllCellInfo(tm: TelephonyManager): List<CellInfo> {
        return try {
            tm.allCellInfo ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    @SuppressLint("MissingPermission")
    private fun safeGetSignalStrength(tm: TelephonyManager): SignalStrength? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        return try {
            tm.signalStrength
        } catch (_: Exception) {
            null
        }
    }

    @SuppressLint("MissingPermission")
    private fun buildSnapshot(
        tm: TelephonyManager,
        cells: List<CellInfo>,
        fallbackSignalStrength: SignalStrength?,
        overrideNetworkType: Int
    ): LteSignalSnapshot {
        val now = System.currentTimeMillis()
        val dataType = safeReadDataNetworkType(tm)
        val carrierName = tm.networkOperatorName.takeIf { !it.isNullOrBlank() }
            ?: tm.simOperatorName.takeIf { !it.isNullOrBlank() }
            ?: "キャリア未検出"

        // --- 4G LTE 取得 ---
        val servingLteCell = selectServingLteCell(cells)
        val primaryLteStrength: CellSignalStrengthLte? = servingLteCell?.cellSignalStrength
        val fallbackLteStrength: CellSignalStrengthLte? = extractFallbackLteStrength(fallbackSignalStrength)
        val lteIdentity: CellIdentityLte? = servingLteCell?.cellIdentity
        val hasLte = primaryLteStrength != null || fallbackLteStrength != null || lteIdentity != null

        val lteRsrp = (primaryLteStrength?.rsrp?.normalizeRange(-140, -43)
            ?: fallbackLteStrength?.rsrp?.normalizeRange(-140, -43))?.toDouble()
        val lteRsrq = (primaryLteStrength?.rsrq?.normalizeRange(-34, 3)
            ?: fallbackLteStrength?.rsrq?.normalizeRange(-34, 3))?.toDouble()
        val lteSinr = primaryLteStrength?.rssnr?.normalizeSinr()
            ?: fallbackLteStrength?.rssnr?.normalizeSinr()
        val earfcn = lteIdentity?.earfcn?.normalizeRange(0, 262143)
        val lteReportedBands = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            lteIdentity?.bands
        } else {
            null
        }
        val lteBandInfo = LteBandResolver.resolve(earfcn, lteReportedBands)
        val ltePci = lteIdentity?.pci?.normalizeRange(0, 503)
        val lteTac = lteIdentity?.tac?.normalizeRange(0, 65535)
        val lteCi = lteIdentity?.ci?.normalizeRange(0, 268435455)
        val lteBandwidthKhz = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lteIdentity?.bandwidth?.normalizeRange(1000, 100000)
        } else {
            null
        }
        val lteTimingAdvance = primaryLteStrength?.timingAdvance?.normalizeRange(0, 1282)
            ?: fallbackLteStrength?.timingAdvance?.normalizeRange(0, 1282)

        val lteRsrpRank = SignalQualityEvaluator.evaluateRsrp(lteRsrp)
        val lteRsrqRank = SignalQualityEvaluator.evaluateRsrq(lteRsrq)
        val lteSinrRank = SignalQualityEvaluator.evaluateSinr(lteSinr)
        val lteOverallRank = SignalQualityEvaluator.evaluateOverall(lteRsrpRank, lteRsrqRank, lteSinrRank)

        // --- 5G NR (SA / NSA) 取得 (Android 10+) ---
        val isNsaOverride = isNsaOverrideType(overrideNetworkType)
        val hasFallbackNr = hasFallbackNrStrength(fallbackSignalStrength)
        val isServiceStateNr = isServiceStateNrActive(tm)
        val nrExtract = extractNrData(
            cells = cells,
            fallbackSignalStrength = fallbackSignalStrength,
            expectNr = dataType == NETWORK_TYPE_NR_COMPAT || isNsaOverride || hasFallbackNr || isServiceStateNr
        )
        val nrData = nrExtract?.data
        val servingNrCell = nrExtract?.servingCell
        val isNrPrimaryRegistered = nrExtract?.isPrimaryRegistered == true
        val hasNr = nrData != null && nrData.hasAnyMeasurement

        val plmn = resolvePlmn(tm, lteIdentity, nrExtract?.plmn)
        val carrierHint = PlmnResolver.resolveCarrierHint(plmn)
        val neighborCells = extractNeighborCells(
            cells = cells,
            servingLteCell = servingLteCell,
            servingNrCell = servingNrCell
        )

        val mode = determineConnectionMode(
            dataNetworkType = dataType,
            overrideNetworkType = overrideNetworkType,
            hasLteCell = hasLte,
            hasNrData = hasNr,
            isNrPrimaryRegistered = isNrPrimaryRegistered
        )

        val networkTypeLabel = formatNetworkTypeLabel(dataType, mode)

        if (!hasLte && !hasNr && mode == CellularConnectionMode.OTHER) {
            val note = when {
                !isLocationServiceEnabled() ->
                    "端末の「位置情報（GPS）」がオフのため、Android の仕様により基地局情報を取得できません。位置情報をオンにしてください。"
                else ->
                    "4G / 5G セルを検出できません。機内モード解除・SIM装着状態・実機での動作を確認してください。"
            }
            return LteSignalSnapshot(
                timestampMillis = now,
                isLteDetected = false,
                isNrDetected = false,
                connectionMode = CellularConnectionMode.OTHER,
                networkTypeLabel = networkTypeLabel,
                carrierName = carrierName,
                statusNote = note
            )
        }

        val overallRank = when (mode) {
            CellularConnectionMode.NR_SA -> nrData?.overallRank ?: SignalQualityRank.UNKNOWN
            CellularConnectionMode.NR_NSA -> {
                if (nrData != null && nrData.overallRank != SignalQualityRank.UNKNOWN) {
                    nrData.overallRank
                } else {
                    lteOverallRank
                }
            }
            CellularConnectionMode.LTE_4G -> lteOverallRank
            CellularConnectionMode.OTHER -> SignalQualityRank.UNKNOWN
        }

        val statusNote = when {
            !isLocationServiceEnabled() && lteIdentity == null && nrData?.nrarfcn == null ->
                "位置情報サービスがオフのため周波数・EARFCN / NR-ARFCN の取得が制限されています。"
            mode == CellularConnectionMode.NR_NSA && !hasNr ->
                "5G NSA（EN-DC）アンカー接続中です。データ通信発生時に 5G NR 側の電波値（SS-RSRP / NR-ARFCN）が取得されます。"
            mode == CellularConnectionMode.NR_SA && !hasNr ->
                "5G SA 接続中ですが、モデムから NR セル詳細がまだ報告されていません（位置情報オン・実機動作を確認してください）。"
            else -> null
        }

        return LteSignalSnapshot(
            timestampMillis = now,
            isLteDetected = hasLte,
            isNrDetected = hasNr || mode == CellularConnectionMode.NR_SA || mode == CellularConnectionMode.NR_NSA,
            connectionMode = mode,
            networkTypeLabel = networkTypeLabel,
            carrierName = carrierName,
            plmn = plmn,
            carrierHint = carrierHint,
            earfcn = earfcn,
            bandInfo = lteBandInfo,
            ltePci = ltePci,
            lteTac = lteTac,
            lteCi = lteCi,
            lteBandwidthKhz = lteBandwidthKhz,
            lteTimingAdvance = lteTimingAdvance,
            rsrpDbm = lteRsrp,
            rsrqDb = lteRsrq,
            sinrDb = lteSinr,
            rsrpRank = lteRsrpRank,
            rsrqRank = lteRsrqRank,
            sinrRank = lteSinrRank,
            nrData = nrData,
            neighborCells = neighborCells,
            overallRank = overallRank,
            statusNote = statusNote
        )
    }

    private data class NrExtraction(
        val data: NrSignalData,
        val isPrimaryRegistered: Boolean,
        val servingCell: CellInfo? = null,
        val plmn: String? = null
    )

    private fun extractNrData(
        cells: List<CellInfo>,
        fallbackSignalStrength: SignalStrength?,
        expectNr: Boolean
    ): NrExtraction? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null

        val nrCells = cells.filterIsInstance<CellInfoNr>()
        val selectedNrCell: CellInfoNr? = selectServingNrCell(nrCells, expectNr)
        val nrIdentity = selectedNrCell?.cellIdentity as? CellIdentityNr
        val primaryNrStrength = selectedNrCell?.cellSignalStrength as? CellSignalStrengthNr
        val fallbackNrStrengths = fallbackSignalStrength
            ?.getCellSignalStrengths(CellSignalStrengthNr::class.java)
            .orEmpty()

        val allStrengths = buildList {
            if (primaryNrStrength != null) add(primaryNrStrength)
            addAll(fallbackNrStrengths)
        }

        if (nrIdentity == null && allStrengths.isEmpty()) {
            return null
        }

        val resolved = selectNrSignalValues(allStrengths.map { it.toNrStrengthCandidate() })
        val ssRsrp = resolved.rsrpDbm
        val ssRsrq = resolved.rsrqDb
        val ssSinr = resolved.sinrDb

        val nrarfcn = nrIdentity?.nrarfcn?.normalizeRange(0, 3279165)
        val pci = nrIdentity?.pci?.normalizeRange(0, 1007)
        val tac = nrIdentity?.tac?.normalizeRange(0, 16777215)
        val nci = nrIdentity?.nci?.takeIf { it in 0L..68719476735L }
        val nrPlmn = PlmnResolver.formatPlmn(nrIdentity?.mccString, nrIdentity?.mncString)
        val reportedBands = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            nrIdentity?.bands
        } else {
            null
        }
        val bandInfo = NrBandResolver.resolve(nrarfcn, reportedBands)

        val rsrpRank = SignalQualityEvaluator.evaluateRsrp(ssRsrp)
        val rsrqRank = SignalQualityEvaluator.evaluateRsrq(ssRsrq)
        val sinrRank = SignalQualityEvaluator.evaluateSinr(ssSinr)
        val overallRank = SignalQualityEvaluator.evaluateOverall(rsrpRank, rsrqRank, sinrRank)

        val data = NrSignalData(
            nrarfcn = nrarfcn,
            bandInfo = bandInfo,
            pci = pci,
            tac = tac,
            nci = nci,
            ssRsrpDbm = ssRsrp,
            ssRsrqDb = ssRsrq,
            ssSinrDb = ssSinr,
            rsrpSourceLabel = resolved.rsrpSourceLabel,
            rsrpRank = rsrpRank,
            rsrqRank = rsrqRank,
            sinrRank = sinrRank,
            overallRank = overallRank
        )

        if (!data.hasAnyMeasurement) return null

        val isPrimary = selectedNrCell != null && (
            selectedNrCell.isRegistered &&
                selectedNrCell.cellConnectionStatus != CellInfo.CONNECTION_SECONDARY_SERVING
            )
        return NrExtraction(
            data = data,
            isPrimaryRegistered = isPrimary,
            servingCell = selectedNrCell,
            plmn = nrPlmn
        )
    }

    private fun resolvePlmn(
        tm: TelephonyManager,
        lteIdentity: CellIdentityLte?,
        nrPlmn: String?
    ): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PlmnResolver.formatPlmn(lteIdentity?.mccString, lteIdentity?.mncString)?.let { return it }
        }
        nrPlmn?.let { return it }
        val rawOp = try {
            tm.networkOperator
        } catch (_: Exception) {
            null
        }
        return PlmnResolver.formatFromNumericOperator(rawOp)
    }

    private fun extractNeighborCells(
        cells: List<CellInfo>,
        servingLteCell: CellInfoLte?,
        servingNrCell: CellInfo?
    ): List<NeighborCellInfo> {
        val neighbors = mutableListOf<NeighborCellInfo>()

        for (cell in cells) {
            if (cell is CellInfoLte && cell !== servingLteCell) {
                val id = cell.cellIdentity
                val sig = cell.cellSignalStrength
                val earfcn = id.earfcn.normalizeRange(0, 262143)
                val pci = id.pci.normalizeRange(0, 503)
                val rsrp = sig.rsrp.normalizeRange(-140, -43)?.toDouble()
                val rsrq = sig.rsrq.normalizeRange(-34, 3)?.toDouble()
                val sinr = sig.rssnr.normalizeSinr()
                val bands = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) id.bands else null
                val bandInfo = LteBandResolver.resolve(earfcn, bands)
                val secondary = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                    cell.cellConnectionStatus == CellInfo.CONNECTION_SECONDARY_SERVING
                if (earfcn != null || pci != null || rsrp != null) {
                    neighbors.add(
                        NeighborCellInfo(
                            isNr = false,
                            isRegistered = cell.isRegistered,
                            isSecondaryServing = secondary,
                            bandInfo = bandInfo,
                            arfcn = earfcn,
                            pci = pci,
                            rsrpDbm = rsrp,
                            rsrqDb = rsrq,
                            sinrDb = sinr
                        )
                    )
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && cell is CellInfoNr && cell !== servingNrCell) {
                val id = cell.cellIdentity as? CellIdentityNr
                val sig = cell.cellSignalStrength as? CellSignalStrengthNr
                val nrarfcn = id?.nrarfcn?.normalizeRange(0, 3279165)
                val pci = id?.pci?.normalizeRange(0, 1007)
                val resolvedNeighbor = sig?.let { selectNrSignalValues(listOf(it.toNrStrengthCandidate())) }
                val rsrp = resolvedNeighbor?.rsrpDbm
                val rsrq = resolvedNeighbor?.rsrqDb
                val sinr = resolvedNeighbor?.sinrDb
                val bands = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) id?.bands else null
                val bandInfo = NrBandResolver.resolve(nrarfcn, bands)
                val secondary = cell.cellConnectionStatus == CellInfo.CONNECTION_SECONDARY_SERVING
                if (nrarfcn != null || pci != null || rsrp != null) {
                    neighbors.add(
                        NeighborCellInfo(
                            isNr = true,
                            isRegistered = cell.isRegistered,
                            isSecondaryServing = secondary,
                            bandInfo = bandInfo,
                            arfcn = nrarfcn,
                            pci = pci,
                            rsrpDbm = rsrp,
                            rsrqDb = rsrq,
                            sinrDb = sinr
                        )
                    )
                }
            }
        }

        return neighbors
            .sortedWith(compareByDescending<NeighborCellInfo> { it.isSecondaryServing }.thenByDescending { it.rsrpDbm ?: Double.NEGATIVE_INFINITY })
            .take(10)
    }

    private fun selectServingNrCell(
        nrCells: List<CellInfoNr>,
        expectNr: Boolean
    ): CellInfoNr? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || nrCells.isEmpty()) return null

        // 各優先階層内で SS-RSRP / CSI-RSRP / dBm を実際に持つセルを最優先で選択
        fun pickBestInTier(candidates: List<CellInfoNr>): CellInfoNr? {
            if (candidates.isEmpty()) return null
            return candidates.maxByOrNull { cell ->
                val sig = cell.cellSignalStrength as? CellSignalStrengthNr
                when {
                    sig == null -> 0
                    normalizeNrRsrp(sig.ssRsrp) != null -> 3
                    normalizeNrRsrp(sig.csiRsrp) != null -> 2
                    normalizeNrRsrp(sig.dbm) != null -> 1
                    else -> 0
                }
            }
        }

        // 1. 5G SA プライマリサービング
        pickBestInTier(
            nrCells.filter { it.isRegistered && it.cellConnectionStatus == CellInfo.CONNECTION_PRIMARY_SERVING }
        )?.let { return it }

        // 2. 5G NSA セカンダリサービング (EN-DC)
        pickBestInTier(
            nrCells.filter { it.cellConnectionStatus == CellInfo.CONNECTION_SECONDARY_SERVING }
        )?.let { return it }

        // 3. 登録済み NR セル
        pickBestInTier(nrCells.filter { it.isRegistered })?.let { return it }

        // 4. 一部 OEM では NSA セカンダリ NR が isRegistered=false で返るため、NR 接続兆候時のみ採用
        return if (expectNr) pickBestInTier(nrCells) else null
    }

    @SuppressLint("MissingPermission")
    private fun isServiceStateNrActive(tm: TelephonyManager): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        return try {
            tm.serviceState?.networkRegistrationInfoList?.any { info ->
                val registered = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    info.isNetworkRegistered
                } else {
                    @Suppress("DEPRECATION")
                    info.isRegistered
                }
                info.transportType == AccessNetworkConstants.TRANSPORT_TYPE_WWAN &&
                    info.domain == NetworkRegistrationInfo.DOMAIN_PS &&
                    registered &&
                    (info.accessNetworkTechnology == NETWORK_TYPE_NR_COMPAT ||
                        info.cellIdentity is CellIdentityNr)
            } == true
        } catch (_: Exception) {
            false
        }
    }

    private fun hasFallbackNrStrength(signalStrength: SignalStrength?): Boolean {
        if (signalStrength == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return signalStrength.getCellSignalStrengths(CellSignalStrengthNr::class.java).isNotEmpty()
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun CellSignalStrengthNr.toNrStrengthCandidate(): NrStrengthCandidate {
        return NrStrengthCandidate(
            ssRsrp = ssRsrp,
            csiRsrp = csiRsrp,
            dbm = dbm,
            ssRsrq = ssRsrq,
            csiRsrq = csiRsrq,
            ssSinr = ssSinr,
            csiSinr = csiSinr
        )
    }

    private fun selectServingLteCell(cells: List<CellInfo>): CellInfoLte? {
        val lteCells = cells.filterIsInstance<CellInfoLte>()
        if (lteCells.isEmpty()) return null

        val registered = lteCells.filter { it.isRegistered }
        if (registered.isEmpty()) return null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            registered.firstOrNull {
                it.cellConnectionStatus == CellInfo.CONNECTION_PRIMARY_SERVING
            }?.let { return it }
        }
        return registered.first()
    }

    private fun extractFallbackLteStrength(signalStrength: SignalStrength?): CellSignalStrengthLte? {
        if (signalStrength == null) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            signalStrength.getCellSignalStrengths(CellSignalStrengthLte::class.java).firstOrNull()
        } else {
            null
        }
    }

    @SuppressLint("MissingPermission")
    private fun safeReadDataNetworkType(tm: TelephonyManager): Int {
        return try {
            tm.dataNetworkType
        } catch (_: Exception) {
            TelephonyManager.NETWORK_TYPE_UNKNOWN
        }
    }

    private fun formatNetworkTypeLabel(dataType: Int, mode: CellularConnectionMode): String {
        return when (mode) {
            CellularConnectionMode.NR_SA -> "5G SA (Standalone)"
            CellularConnectionMode.NR_NSA -> "5G NSA (4G アンカー + 5G NR)"
            CellularConnectionMode.LTE_4G -> "4G LTE"
            CellularConnectionMode.OTHER -> when (dataType) {
                TelephonyManager.NETWORK_TYPE_IWLAN -> "IWLAN (Wi-Fi通話)"
                TelephonyManager.NETWORK_TYPE_HSPAP -> "3G (HSPA+)"
                TelephonyManager.NETWORK_TYPE_HSPA,
                TelephonyManager.NETWORK_TYPE_HSDPA,
                TelephonyManager.NETWORK_TYPE_HSUPA,
                TelephonyManager.NETWORK_TYPE_UMTS -> "3G"
                TelephonyManager.NETWORK_TYPE_EDGE,
                TelephonyManager.NETWORK_TYPE_GPRS -> "2G"
                TelephonyManager.NETWORK_TYPE_UNKNOWN -> "未接続 / 不明"
                else -> "その他 (Type $dataType)"
            }
        }
    }

    private fun unavailableSnapshot(
        networkTypeLabel: String,
        statusNote: String
    ): LteSignalSnapshot = LteSignalSnapshot(
        timestampMillis = System.currentTimeMillis(),
        isLteDetected = false,
        isNrDetected = false,
        connectionMode = CellularConnectionMode.OTHER,
        networkTypeLabel = networkTypeLabel,
        carrierName = "-",
        overallRank = SignalQualityRank.UNKNOWN,
        statusNote = statusNote
    )

    private fun Int.normalizeRange(min: Int, max: Int): Int? {
        if (this == UNAVAILABLE) return null
        return if (this in min..max) this else null
    }

    private fun Int.normalizeSinr(): Int? {
        if (this == UNAVAILABLE) return null
        return when (this) {
            in -20..30 -> this
            in 31..300 -> this / 10
            in -200..-21 -> this / 10
            else -> null
        }
    }

    internal data class NrStrengthCandidate(
        val ssRsrp: Int? = null,
        val csiRsrp: Int? = null,
        val dbm: Int? = null,
        val ssRsrq: Int? = null,
        val csiRsrq: Int? = null,
        val ssSinr: Int? = null,
        val csiSinr: Int? = null
    )

    internal data class ResolvedNrSignalValues(
        val rsrpDbm: Double?,
        val rsrpSourceLabel: String,
        val rsrqDb: Double?,
        val sinrDb: Int?
    )

    companion object {
        private const val UNAVAILABLE = Int.MAX_VALUE
        internal const val MIN_POLL_INTERVAL_MILLIS = 500L
        internal const val NR_RSRP_MIN_DBM = -156
        internal const val NR_RSRP_MAX_DBM = -31
        internal const val NETWORK_TYPE_NR_COMPAT = 20
        internal const val OVERRIDE_NONE = 0
        internal const val OVERRIDE_NR_NSA = 3
        internal const val OVERRIDE_NR_NSA_MMWAVE = 4
        internal const val OVERRIDE_NR_ADVANCED = 5

        /**
         * 3GPP TS 38.133 / Android 13+ 準拠の NR SS-RSRP 有効範囲 (-156..-31 dBm) を正規化する。
         */
        internal fun normalizeNrRsrp(raw: Int?): Double? {
            if (raw == null || raw == UNAVAILABLE) return null
            return if (raw in NR_RSRP_MIN_DBM..NR_RSRP_MAX_DBM) raw.toDouble() else null
        }

        private fun normalizeNrRsrq(raw: Int?): Double? {
            if (raw == null || raw == UNAVAILABLE) return null
            return if (raw in -43..20) raw.toDouble() else null
        }

        private fun normalizeNrSinr(raw: Int?): Int? {
            if (raw == null || raw == UNAVAILABLE) return null
            return if (raw in -23..40) raw else null
        }

        /**
         * 複数ソース（CellInfoNr / SignalStrength 群）から、SS 値を全候補横断で最優先採用し、
         * 未報告時のみ CSI 値や NR dBm 値へフォールバックする。
         */
        internal fun selectNrSignalValues(candidates: List<NrStrengthCandidate>): ResolvedNrSignalValues {
            var rsrpDbm: Double? = null
            var rsrpSource = "SS-RSRP"

            candidates.firstNotNullOfOrNull { normalizeNrRsrp(it.ssRsrp) }?.let {
                rsrpDbm = it
                rsrpSource = "SS-RSRP"
            } ?: candidates.firstNotNullOfOrNull { normalizeNrRsrp(it.csiRsrp) }?.let {
                rsrpDbm = it
                rsrpSource = "CSI-RSRP"
            } ?: candidates.firstNotNullOfOrNull { normalizeNrRsrp(it.dbm) }?.let {
                rsrpDbm = it
                rsrpSource = "NR dBm"
            }

            val rsrqDb = candidates.firstNotNullOfOrNull { normalizeNrRsrq(it.ssRsrq) }
                ?: candidates.firstNotNullOfOrNull { normalizeNrRsrq(it.csiRsrq) }

            val sinrDb = candidates.firstNotNullOfOrNull { normalizeNrSinr(it.ssSinr) }
                ?: candidates.firstNotNullOfOrNull { normalizeNrSinr(it.csiSinr) }

            return ResolvedNrSignalValues(
                rsrpDbm = rsrpDbm,
                rsrpSourceLabel = rsrpSource,
                rsrqDb = rsrqDb,
                sinrDb = sinrDb
            )
        }

        private fun isNsaOverrideType(overrideType: Int): Boolean {
            return overrideType == OVERRIDE_NR_NSA ||
                overrideType == OVERRIDE_NR_NSA_MMWAVE ||
                overrideType == OVERRIDE_NR_ADVANCED
        }

        /**
         * 4G LTE / 5G NSA (EN-DC) / 5G SA を判別する純粋ロジック。
         */
        internal fun determineConnectionMode(
            dataNetworkType: Int,
            overrideNetworkType: Int,
            hasLteCell: Boolean,
            hasNrData: Boolean,
            isNrPrimaryRegistered: Boolean
        ): CellularConnectionMode {
            if (dataNetworkType == NETWORK_TYPE_NR_COMPAT) {
                return if (!hasLteCell || isNrPrimaryRegistered) {
                    CellularConnectionMode.NR_SA
                } else {
                    CellularConnectionMode.NR_NSA
                }
            }

            if (isNsaOverrideType(overrideNetworkType) && (dataNetworkType == TelephonyManager.NETWORK_TYPE_LTE || hasLteCell)) {
                return CellularConnectionMode.NR_NSA
            }

            if (hasLteCell && hasNrData) {
                return CellularConnectionMode.NR_NSA
            }

            if (hasNrData) {
                return CellularConnectionMode.NR_SA
            }

            if (hasLteCell || dataNetworkType == TelephonyManager.NETWORK_TYPE_LTE) {
                return CellularConnectionMode.LTE_4G
            }

            return CellularConnectionMode.OTHER
        }
    }
}
