package com.cdr.analyzer.engine

import com.cdr.analyzer.data.local.entity.CdrRecordEntity
import com.cdr.analyzer.data.local.entity.TowerCoordinateEntity
import com.cdr.analyzer.data.local.entity.TowerReferenceEntity
import com.cdr.analyzer.data.model.ExtractedTowerKey
import com.cdr.analyzer.data.model.MappedTowerInfo
import com.cdr.analyzer.data.model.TowerCluster
import com.cdr.analyzer.data.model.TowerFilterState
import com.cdr.analyzer.data.model.TowerIntelligenceDashboard
import com.cdr.analyzer.data.model.TowerTimelineEvent
import com.cdr.analyzer.data.model.TowerVerificationStatus
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.math.abs

data class TowerImportRow(
    val mcc: String?,
    val mnc: String?,
    val lac: String?,
    val tac: String?,
    val cellId: String,
    val cgi: String?,
    val ecgi: String?,
    val eNodeBId: String?,
    val gNodeBId: String?,
    val latitude: Double?,
    val longitude: Double?,
    val operatorName: String?,
    val networkTechnology: String?,
    val locationName: String?,
    val sourceName: String,
    val isVerified: Boolean
)

/**
 * Identifies cell towers using composite network identifiers (never bare Cell ID alone),
 * matches against TowerReference, clusters nearby towers, and applies multi-filters.
 * Never fabricates coordinates or draws continuous tracking paths between discrete events.
 */
object TowerIntelligenceEngine {

    private val DAY_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneOffset.UTC)
    private val CGI_RE = Regex("^(\\d{3})[-:/\\s]?(\\d{2,3})[-:/\\s]?(\\d{1,6})[-:/\\s]?([0-9A-Fa-f]{1,12})$")
    private val RAW_JSON_KV = Regex("\"([^\"]+)\"\\s*:\\s*\"([^\"]*)\"")
    private val RAW_PLAIN_KV = Regex("(?i)\\b(mcc|mnc|lac|lac_id|tac|tac_id|cell_id|cellid|cgi|ecgi|enodeb_id|enodeb|enb_id|gnodeb_id|gnodeb|gnb_id)\\s*[=:]\\s*([A-Za-z0-9:/-]+)")

    private fun extractRawMap(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        val map = LinkedHashMap<String, String>()
        RAW_JSON_KV.findAll(raw).forEach { m ->
            val k = CsvParserUtils.normalizeHeader(m.groupValues[1])
            val v = m.groupValues[2].trim()
            if (k.isNotEmpty() && v.isNotEmpty() && !v.equals("NA", true)) map[k] = v
        }
        if (map.isEmpty()) {
            RAW_PLAIN_KV.findAll(raw).forEach { m ->
                val k = CsvParserUtils.normalizeHeader(m.groupValues[1])
                val v = m.groupValues[2].trim()
                if (k.isNotEmpty() && v.isNotEmpty() && !v.equals("NA", true)) map[k] = v
            }
        }
        return map
    }

    private fun cleanToken(v: String?): String? =
        v?.trim()?.takeIf { it.isNotEmpty() && !it.equals("NA", true) && !it.equals("NULL", true) }

    fun extractTowerKey(record: CdrRecordEntity): ExtractedTowerKey? {
        val rawMap = extractRawMap(record.originalRawRecord)
        val rawCgi = cleanToken(rawMap["cgi"] ?: rawMap["cell_global_id"] ?: rawMap["cell_global_identity"])
        val rawEcgi = cleanToken(rawMap["ecgi"] ?: rawMap["eutran_cgi"] ?: rawMap["eutran_cell_global_id"])
        val rawCell = cleanToken(record.cellId)
            ?: cleanToken(rawMap["cell_id"] ?: rawMap["cellid"])
            ?: rawCgi
            ?: rawEcgi
            ?: return null

        var mcc: String? = cleanToken(rawMap["mcc"] ?: rawMap["mobile_country_code"])
        var mnc: String? = cleanToken(rawMap["mnc"] ?: rawMap["mobile_network_code"])
        var lac: String? = cleanToken(record.lac) ?: cleanToken(rawMap["lac"] ?: rawMap["lac_id"] ?: rawMap["location_area_code"])
        var tac: String? = cleanToken(rawMap["tac"] ?: rawMap["tac_id"] ?: rawMap["tracking_area_code"])
        var cell = rawCell
        var cgi: String? = rawCgi
        var ecgi: String? = rawEcgi
        val eNodeBId: String? = cleanToken(rawMap["enodeb_id"] ?: rawMap["enodeb"] ?: rawMap["enb_id"] ?: rawMap["enb"])
        val gNodeBId: String? = cleanToken(rawMap["gnodeb_id"] ?: rawMap["gnodeb"] ?: rawMap["gnb_id"] ?: rawMap["gnb"])

        val parseCandidate = rawEcgi ?: rawCgi ?: rawCell
        CGI_RE.matchEntire(parseCandidate)?.let { m ->
            mcc = mcc ?: m.groupValues[1]
            mnc = mnc ?: m.groupValues[2]
            val area = m.groupValues[3]
            val parsedCell = m.groupValues[4]
            if (rawEcgi != null || tac != null) {
                tac = tac ?: area
                cell = if (rawCell == rawEcgi || rawCell == rawCgi) parsedCell else cell
                ecgi = ecgi ?: "$mcc-$mnc-$tac-$cell"
            } else {
                lac = lac ?: area
                cell = if (rawCell == rawCgi) parsedCell else cell
                cgi = cgi ?: "$mcc-$mnc-$lac-$cell"
            }
        }

        val imsi = record.imsi?.trim().orEmpty()
        if (mcc == null && imsi.length >= 5 && imsi.all { it.isDigit() }) {
            mcc = imsi.substring(0, 3)
            mnc = imsi.substring(3, 5)
        }

        val loc = record.location.orEmpty().uppercase()
        val tech = when {
            gNodeBId != null || "5G" in loc || "NR" in loc -> "5G"
            eNodeBId != null || ecgi != null || "4G" in loc || "LTE" in loc -> "4G"
            "3G" in loc || "UMTS" in loc -> "3G"
            "2G" in loc || "GSM" in loc -> "2G"
            cell.any { it in 'A'..'F' || it in 'a'..'f' } -> "4G"
            else -> null
        }

        val lacVal = lac
        if (tac == null && tech == "4G" && lacVal != null && lacVal.all { it.isDigit() }) {
            tac = lacVal
        }
        if (ecgi == null && tech == "4G" && mcc != null && mnc != null && tac != null) {
            ecgi = "$mcc-$mnc-$tac-$cell"
        }

        return ExtractedTowerKey(
            mcc = mcc,
            mnc = mnc,
            lac = lac,
            tac = tac,
            cellId = cell,
            cgi = cgi,
            ecgi = ecgi,
            eNodeBId = eNodeBId,
            gNodeBId = gNodeBId,
            operatorName = record.operatorName?.takeIf { it.isNotBlank() },
            networkTechnology = tech
        )
    }

    fun matchTower(key: ExtractedTowerKey, refs: List<TowerReferenceEntity>): TowerReferenceEntity? {
        if (refs.isEmpty()) return null
        if (!key.cgi.isNullOrBlank()) refs.firstOrNull { it.cgi == key.cgi }?.let { return it }
        if (!key.ecgi.isNullOrBlank()) refs.firstOrNull { it.ecgi == key.ecgi }?.let { return it }

        if (!key.mcc.isNullOrBlank() && !key.mnc.isNullOrBlank()) {
            if (!key.lac.isNullOrBlank()) {
                refs.firstOrNull {
                    it.mcc == key.mcc && it.mnc == key.mnc && it.lac == key.lac && it.cellId == key.cellId
                }?.let { return it }
            }
            if (!key.tac.isNullOrBlank()) {
                refs.firstOrNull {
                    it.mcc == key.mcc && it.mnc == key.mnc && it.tac == key.tac && it.cellId == key.cellId
                }?.let { return it }
            }
        }

        if (!key.lac.isNullOrBlank()) {
            refs.firstOrNull { it.lac == key.lac && it.cellId == key.cellId }?.let { return it }
        }
        if (!key.tac.isNullOrBlank()) {
            refs.firstOrNull { it.tac == key.tac && it.cellId == key.cellId }?.let { return it }
        }

        val unambiguous = refs.filter { it.cellId == key.cellId && it.lac.isNullOrBlank() && it.tac.isNullOrBlank() }
        return if (unambiguous.size == 1) unambiguous.first() else null
    }

    fun buildDashboard(
        records: List<CdrRecordEntity>,
        refs: List<TowerReferenceEntity>,
        coords: List<TowerCoordinateEntity>,
        filter: TowerFilterState = TowerFilterState()
    ): TowerIntelligenceDashboard {
        val coordMap = coords.associateBy { it.towerId }
        val grouped = LinkedHashMap<String, MutableList<Pair<CdrRecordEntity, Pair<ExtractedTowerKey, TowerReferenceEntity?>>>>()
        val events = ArrayList<TowerTimelineEvent>()

        for (r in records) {
            val evt = r.eventType.orEmpty().uppercase()
            val isIn = evt == "INCOMING"
            val isOut = evt == "OUTGOING"
            val isSms = evt == "SMS_IN" || evt == "SMS_OUT"
            if (isIn && !filter.includeIncoming) continue
            if (isOut && !filter.includeOutgoing) continue
            if (isSms && !filter.includeSms) continue

            if (filter.phoneNumber.isNotBlank()) {
                val q = filter.phoneNumber.trim()
                if (r.callingNumber?.contains(q) != true && r.calledNumber?.contains(q) != true) continue
            }

            val day = r.callTimestamp?.let { DAY_FMT.format(Instant.ofEpochMilli(it)) }.orEmpty()
            if (filter.dateFrom.isNotBlank() && day.isNotBlank() && day < filter.dateFrom.trim()) continue
            if (filter.dateTo.isNotBlank() && day.isNotBlank() && day > filter.dateTo.trim()) continue

            val key = extractTowerKey(r) ?: continue
            val matched = matchTower(key, refs)

            if (filter.mcc.isNotBlank() && (matched?.mcc ?: key.mcc) != filter.mcc.trim()) continue
            if (filter.mnc.isNotBlank() && (matched?.mnc ?: key.mnc) != filter.mnc.trim()) continue
            if (filter.lac.isNotBlank() && (matched?.lac ?: key.lac) != filter.lac.trim()) continue
            if (filter.tac.isNotBlank() && (matched?.tac ?: key.tac) != filter.tac.trim()) continue
            if (filter.cellId.isNotBlank() && !key.cellId.contains(filter.cellId.trim(), true)) continue

            val op = matched?.operatorName ?: key.operatorName
            if (filter.operator.isNotBlank() && !op.orEmpty().contains(filter.operator.trim(), true)) continue

            val tech = matched?.networkTechnology ?: key.networkTechnology
            if (filter.technology.isNotBlank() && !tech.orEmpty().equals(filter.technology.trim(), true)) continue

            val refCoord = matched?.let { coordMap[it.towerId] }
            val status = resolveStatus(refCoord, r)
            if (filter.verificationStatus.isNotBlank() && status.name != filter.verificationStatus.trim().uppercase()) continue

            val compKey = matched?.let { "REF:${it.towerId}" } ?: key.compositeKey()
            grouped.getOrPut(compKey) { ArrayList() }.add(r to (key to matched))

            events.add(
                TowerTimelineEvent(
                    recordId = r.recordId,
                    towerCompositeKey = compKey,
                    cellId = key.cellId,
                    phoneNumber = r.callingNumber ?: r.calledNumber.orEmpty(),
                    otherParty = r.calledNumber,
                    direction = r.eventType,
                    durationSeconds = r.durationSeconds ?: 0L,
                    timestamp = r.callTimestamp,
                    dayLabel = day,
                    sourceFileName = r.originalFilename,
                    originalRowNumber = r.originalRowNumber,
                    hasVerifiedLocation = status == TowerVerificationStatus.VERIFIED
                )
            )
        }

        val infos = grouped.map { (compKey, items) ->
            val firstPair = items.first().second
            val key = firstPair.first
            val ref = firstPair.second
            val refCoord = ref?.let { coordMap[it.towerId] }
            val cdrCoordRow = items.firstOrNull { (rec, _) ->
                rec.latitude != null && rec.longitude != null && isValidCoord(rec.latitude, rec.longitude)
            }?.first

            val lat: Double?
            val lon: Double?
            val src: String?
            val status: TowerVerificationStatus
            when {
                refCoord != null && isValidCoord(refCoord.latitude, refCoord.longitude) -> {
                    lat = refCoord.latitude
                    lon = refCoord.longitude
                    src = refCoord.coordinateSource
                    status = if (refCoord.verificationStatus == "VERIFIED") TowerVerificationStatus.VERIFIED else TowerVerificationStatus.UNVERIFIED
                }
                cdrCoordRow != null -> {
                    lat = cdrCoordRow.latitude
                    lon = cdrCoordRow.longitude
                    src = "CDR_SUPPLIED (Unverified)"
                    status = TowerVerificationStatus.UNVERIFIED
                }
                else -> {
                    lat = null
                    lon = null
                    src = null
                    status = TowerVerificationStatus.UNAVAILABLE
                }
            }

            val daily = sortedMapOf<String, Int>()
            val hourly = IntArray(24)
            val contacts = HashSet<String>()
            var inc = 0; var out = 0; var sms = 0; var dur = 0L
            var minTs: Long? = null; var maxTs: Long? = null

            for ((rec, _) in items) {
                when (rec.eventType.orEmpty().uppercase()) {
                    "INCOMING" -> inc++
                    "OUTGOING" -> out++
                    "SMS_IN", "SMS_OUT" -> sms++
                }
                dur += rec.durationSeconds ?: 0L
                rec.callingNumber?.let { contacts.add(it) }
                rec.calledNumber?.let { contacts.add(it) }
                rec.callTimestamp?.let { ts ->
                    val curMin = minTs
                    val curMax = maxTs
                    if (curMin == null || ts < curMin) minTs = ts
                    if (curMax == null || ts > curMax) maxTs = ts
                    val zdt = Instant.ofEpochMilli(ts).atZone(ZoneOffset.UTC)
                    val d = DAY_FMT.format(zdt)
                    daily[d] = (daily[d] ?: 0) + 1
                    hourly[zdt.hour]++
                }
            }

            MappedTowerInfo(
                compositeKey = compKey,
                towerId = ref?.towerId,
                mcc = ref?.mcc ?: key.mcc,
                mnc = ref?.mnc ?: key.mnc,
                lac = ref?.lac ?: key.lac,
                tac = ref?.tac ?: key.tac,
                cellId = ref?.cellId ?: key.cellId,
                cgi = ref?.cgi ?: key.cgi,
                ecgi = ref?.ecgi ?: key.ecgi,
                eNodeBId = ref?.eNodeBId ?: key.eNodeBId,
                gNodeBId = ref?.gNodeBId ?: key.gNodeBId,
                operatorName = ref?.operatorName ?: key.operatorName,
                networkTechnology = ref?.networkTechnology ?: key.networkTechnology,
                locationName = ref?.locationName ?: items.firstOrNull { !it.first.location.isNullOrBlank() }?.first?.location,
                latitude = lat,
                longitude = lon,
                coordinateSource = src,
                verificationStatus = status,
                totalRecords = items.size,
                incomingCalls = inc,
                outgoingCalls = out,
                smsEvents = sms,
                totalDurationSeconds = dur,
                uniqueContactCount = contacts.size,
                firstActivity = minTs,
                lastActivity = maxTs,
                dailyCounts = daily,
                hourlyCounts = hourly.toList()
            )
        }.sortedByDescending { it.totalRecords }

        val mapped = infos.filter { it.hasCoordinates }
        val unmatched = infos.filter { !it.hasCoordinates }
        val dailyTotal = sortedMapOf<String, Int>()
        events.forEach { if (it.dayLabel.isNotBlank()) dailyTotal[it.dayLabel] = (dailyTotal[it.dayLabel] ?: 0) + 1 }

        return TowerIntelligenceDashboard(
            totalDetectedTowers = infos.size,
            verifiedTowersCount = infos.count { it.verificationStatus == TowerVerificationStatus.VERIFIED },
            unverifiedTowersCount = infos.count { it.verificationStatus == TowerVerificationStatus.UNVERIFIED },
            unavailableLocationsCount = unmatched.size,
            totalAssociatedRecords = infos.sumOf { it.totalRecords },
            mappedTowers = mapped,
            unmatchedTowers = unmatched,
            clusters = buildClusters(mapped),
            timelineEvents = events.sortedBy { it.timestamp ?: Long.MAX_VALUE },
            operatorDistribution = infos.groupingBy { it.operatorName ?: "Unknown" }.eachCount(),
            technologyDistribution = infos.groupingBy { it.networkTechnology ?: "Unknown" }.eachCount(),
            dailyTowerActivity = dailyTotal
        )
    }

    private fun resolveStatus(refCoord: TowerCoordinateEntity?, rec: CdrRecordEntity): TowerVerificationStatus = when {
        refCoord != null && isValidCoord(refCoord.latitude, refCoord.longitude) && refCoord.verificationStatus == "VERIFIED" ->
            TowerVerificationStatus.VERIFIED
        refCoord != null && isValidCoord(refCoord.latitude, refCoord.longitude) ->
            TowerVerificationStatus.UNVERIFIED
        rec.latitude != null && rec.longitude != null && isValidCoord(rec.latitude, rec.longitude) ->
            TowerVerificationStatus.UNVERIFIED
        else -> TowerVerificationStatus.UNAVAILABLE
    }

    fun buildClusters(towers: List<MappedTowerInfo>, degGap: Double = 0.015): List<TowerCluster> {
        val seen = BooleanArray(towers.size)
        val out = ArrayList<TowerCluster>()
        var seq = 0
        for (i in towers.indices) {
            if (seen[i]) continue
            val t = towers[i]
            val lat = t.latitude ?: continue
            val lon = t.longitude ?: continue
            seen[i] = true
            val group = mutableListOf(t)
            for (j in i + 1 until towers.size) {
                if (seen[j]) continue
                val o = towers[j]
                val oLat = o.latitude ?: continue
                val oLon = o.longitude ?: continue
                if (abs(lat - oLat) <= degGap && abs(lon - oLon) <= degGap) {
                    seen[j] = true
                    group.add(o)
                }
            }
            seq++
            out.add(
                TowerCluster(
                    clusterId = "C$seq",
                    latitude = group.mapNotNull { it.latitude }.average(),
                    longitude = group.mapNotNull { it.longitude }.average(),
                    towers = group,
                    totalRecords = group.sumOf { it.totalRecords }
                )
            )
        }
        return out
    }

    fun isValidCoord(lat: Double, lon: Double): Boolean =
        !lat.isNaN() && !lon.isNaN() && lat in -90.0..90.0 && lon in -180.0..180.0 && !(lat == 0.0 && lon == 0.0)

    /** Verified coordinates are protected from automatic overwrite by unverified imports. */
    fun mayOverwrite(existingStatus: String, incomingVerified: Boolean): Boolean =
        !(existingStatus == "VERIFIED" && !incomingVerified)

    fun parseReferenceRows(
        headers: List<String>,
        rows: List<List<String>>,
        sourceName: String,
        markVerified: Boolean
    ): Pair<List<TowerImportRow>, Int> {
        val norm = headers.map { CsvParserUtils.normalizeHeader(it) }
        fun idxOf(vararg names: String): Int = norm.indexOfFirst { it in names }

        val cCell = idxOf("cell_id", "cellid", "cell", "cid", "cgi", "ecgi")
        if (cCell < 0) return emptyList<TowerImportRow>() to rows.size

        val cMcc = idxOf("mcc")
        val cMnc = idxOf("mnc")
        val cLac = idxOf("lac", "lac_id")
        val cTac = idxOf("tac", "tac_id")
        val cCgi = idxOf("cgi")
        val cEcgi = idxOf("ecgi")
        val cEnb = idxOf("enodeb_id", "enodeb", "enb")
        val cGnb = idxOf("gnodeb_id", "gnodeb", "gnb")
        val cLat = idxOf("latitude", "lat")
        val cLon = idxOf("longitude", "lon", "lng", "long")
        val cOp = idxOf("operator", "carrier", "provider")
        val cTech = idxOf("technology", "network_technology", "radio", "tech")
        val cLoc = idxOf("location", "site", "site_name", "address")

        val parsed = ArrayList<TowerImportRow>()
        var invalid = 0
        for (r in rows) {
            fun get(i: Int): String? = if (i >= 0) r.getOrNull(i)?.trim()?.takeIf { it.isNotEmpty() } else null
            val cid = get(cCell)
            if (cid == null) {
                invalid++
                continue
            }
            val lat = get(cLat)?.toDoubleOrNull()
            val lon = get(cLon)?.toDoubleOrNull()
            val okCoord = lat != null && lon != null && isValidCoord(lat, lon)
            if ((lat != null || lon != null) && !okCoord) { invalid++; continue }
            parsed.add(
                TowerImportRow(
                    mcc = get(cMcc), mnc = get(cMnc), lac = get(cLac), tac = get(cTac),
                    cellId = cid, cgi = get(cCgi), ecgi = get(cEcgi),
                    eNodeBId = get(cEnb), gNodeBId = get(cGnb),
                    latitude = if (okCoord) lat else null,
                    longitude = if (okCoord) lon else null,
                    operatorName = get(cOp), networkTechnology = get(cTech), locationName = get(cLoc),
                    sourceName = sourceName, isVerified = markVerified && okCoord
                )
            )
        }
        return parsed to invalid
    }
}
