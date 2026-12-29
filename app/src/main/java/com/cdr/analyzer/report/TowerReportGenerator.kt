package com.cdr.analyzer.report

import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.cdr.analyzer.data.model.TowerIntelligenceDashboard
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generates Tower Intelligence Reports in PDF and Excel (.xlsx OOXML) formats.
 */
object TowerReportGenerator {

    private val dtFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

    fun buildLines(
        caseName: String,
        selectedPhone: String?,
        dashboard: TowerIntelligenceDashboard
    ): List<String> {
        val out = mutableListOf<String>()
        out.add("TOWER INTELLIGENCE & CALL ACTIVITY REPORT")
        out.add("Case: $caseName | Generated: ${dtFmt.format(Date())}")
        if (!selectedPhone.isNullOrBlank()) {
            out.add("Filtered Phone Number: $selectedPhone")
        }
        out.add("LIMITATION: ${dashboard.disclaimer}")
        out.add("--- SUMMARY ---")
        out.add("Detected Towers: ${dashboard.totalDetectedTowers}")
        out.add("Verified Locations: ${dashboard.verifiedTowersCount}")
        out.add("Unverified Locations: ${dashboard.unverifiedTowersCount}")
        out.add("Unmatched (No Coordinates): ${dashboard.unavailableLocationsCount}")
        val totalIn = (dashboard.mappedTowers + dashboard.unmatchedTowers).sumOf { it.incomingCalls }
        val totalOut = (dashboard.mappedTowers + dashboard.unmatchedTowers).sumOf { it.outgoingCalls }
        val totalSms = (dashboard.mappedTowers + dashboard.unmatchedTowers).sumOf { it.smsEvents }
        out.add("Total Associated Records: ${dashboard.totalAssociatedRecords} (In: $totalIn | Out: $totalOut | SMS: $totalSms)")

        out.add("--- MAPPED TOWERS ---")
        dashboard.mappedTowers.forEach { t ->
            val extra = listOfNotNull(
                t.cgi?.let { "CGI=$it" },
                t.ecgi?.let { "ECGI=$it" },
                t.eNodeBId?.let { "eNB=$it" },
                t.gNodeBId?.let { "gNB=$it" }
            ).joinToString(" ")
            out.add(
                "Cell=${t.cellId} | LAC=${t.lac ?: "-"} | TAC=${t.tac ?: "-"} | " +
                    "MCC/MNC=${t.mcc ?: "-"}/${t.mnc ?: "-"} | ${t.operatorName ?: "-"} | " +
                    "${t.networkTechnology ?: "-"} | Coords=${t.locationLabel} | " +
                    "Status=${t.verificationStatus.name} | Recs=${t.totalRecords} (In:${t.incomingCalls}, Out:${t.outgoingCalls}, SMS:${t.smsEvents}) | Dur=${t.totalDurationSeconds}s" +
                    if (extra.isNotEmpty()) " | $extra" else ""
            )
        }

        if (dashboard.unmatchedTowers.isNotEmpty()) {
            out.add("--- UNMATCHED CELL IDs (TOWER LOCATION NOT AVAILABLE) ---")
            dashboard.unmatchedTowers.forEach { t ->
                out.add("Cell=${t.cellId} | LAC=${t.lac ?: "-"} | TAC=${t.tac ?: "-"} | Recs=${t.totalRecords} | Status=Tower Location Not Available")
            }
        }

        if (dashboard.timelineEvents.isNotEmpty()) {
            out.add("--- HISTORICAL TIMELINE & SOURCE REFERENCES (FIRST 40) ---")
            dashboard.timelineEvents.take(40).forEach { e ->
                val ts = e.timestamp?.let { dtFmt.format(Date(it)) } ?: e.dayLabel
                out.add("$ts | Cell=${e.cellId} | ${e.phoneNumber} | ${e.direction ?: "-"} | ${e.durationSeconds}s | Ref=${e.sourceFileName} #Row ${e.originalRowNumber}")
            }
        }
        return out
    }

    fun exportPdf(
        caseName: String,
        selectedPhone: String?,
        dashboard: TowerIntelligenceDashboard,
        outputFile: File
    ): File {
        outputFile.parentFile?.mkdirs()
        val pdf = PdfDocument()
        val w = 595
        val h = 842
        val margin = 32f
        val bg = Paint().apply { color = Color.parseColor("#047857") }
        val head = Paint().apply { color = Color.WHITE; textSize = 14f; isFakeBoldText = true; isAntiAlias = true }
        val sec = Paint().apply { color = Color.parseColor("#064E3B"); textSize = 10.5f; isFakeBoldText = true; isAntiAlias = true }
        val body = Paint().apply { color = Color.parseColor("#0F241C"); textSize = 8f; isAntiAlias = true }

        var pageNo = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(w, h, pageNo).create())
        var c = page.canvas
        c.drawRect(0f, 0f, w.toFloat(), 58f, bg)
        c.drawText("Tower Intelligence Report — $caseName", margin, 34f, head)

        var y = 74f
        // Draw vector map snapshot of mapped towers (discrete sector markers only, no tracking paths)
        val mapped = dashboard.mappedTowers.filter { it.latitude != null && it.longitude != null }
        if (mapped.isNotEmpty()) {
            val mapTop = y
            val mapBottom = y + 140f
            val mapLeft = margin
            val mapRight = w - margin
            val mapBg = Paint().apply { color = Color.parseColor("#EAF7F0") }
            val border = Paint().apply { color = Color.parseColor("#047857"); style = Paint.Style.STROKE; strokeWidth = 1f }
            val grid = Paint().apply { color = Color.parseColor("#B7E4C7"); strokeWidth = 0.6f }
            c.drawRect(mapLeft, mapTop, mapRight, mapBottom, mapBg)
            c.drawRect(mapLeft, mapTop, mapRight, mapBottom, border)
            for (i in 1..3) {
                val gx = mapLeft + (mapRight - mapLeft) * i / 4f
                val gy = mapTop + (mapBottom - mapTop) * i / 4f
                c.drawLine(gx, mapTop, gx, mapBottom, grid)
                c.drawLine(mapLeft, gy, mapRight, gy, grid)
            }
            val minLat = mapped.minOf { it.latitude!! }
            val maxLat = mapped.maxOf { it.latitude!! }
            val minLon = mapped.minOf { it.longitude!! }
            val maxLon = mapped.maxOf { it.longitude!! }
            val latSpan = (maxLat - minLat).takeIf { it > 0.0005 } ?: 0.02
            val lonSpan = (maxLon - minLon).takeIf { it > 0.0005 } ?: 0.02
            val pad = 18f
            val verifiedPaint = Paint().apply { color = Color.parseColor("#047857"); isAntiAlias = true }
            val unverifiedPaint = Paint().apply { color = Color.parseColor("#D97706"); isAntiAlias = true }
            val haloPaint = Paint().apply { color = Color.argb(40, 4, 120, 87); isAntiAlias = true }
            val lblPaint = Paint().apply { color = Color.parseColor("#064E3B"); textSize = 6.5f; isAntiAlias = true }

            mapped.take(30).forEach { t ->
                val nx = ((t.longitude!! - minLon) / lonSpan).toFloat()
                val ny = (1.0 - (t.latitude!! - minLat) / latSpan).toFloat()
                val cx = mapLeft + pad + nx * (mapRight - mapLeft - pad * 2)
                val cy = mapTop + pad + ny * (mapBottom - mapTop - pad * 2)
                c.drawCircle(cx, cy, 10f, haloPaint)
                c.drawCircle(cx, cy, 4f, if (t.verificationStatus.name == "VERIFIED") verifiedPaint else unverifiedPaint)
                c.drawText(t.cellId, cx + 6f, cy + 2f, lblPaint)
            }
            c.drawText(
                "Map Snapshot (${mapped.size} towers • Green=Verified, Amber=Unverified • Discrete events only, NO tracking paths)",
                mapLeft + 6f,
                mapBottom - 5f,
                lblPaint
            )
            y = mapBottom + 18f
        }

        for (line in buildLines(caseName, selectedPhone, dashboard)) {
            if (y > h - 38f) {
                pdf.finishPage(page)
                pageNo++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(w, h, pageNo).create())
                c = page.canvas
                y = 36f
            }
            val isSec = line.startsWith("---")
            c.drawText(line.take(105), margin, y, if (isSec) sec else body)
            y += 13f
        }
        pdf.finishPage(page)
        FileOutputStream(outputFile).use { pdf.writeTo(it) }
        pdf.close()
        return outputFile
    }

    fun exportXlsx(
        caseName: String,
        selectedPhone: String?,
        dashboard: TowerIntelligenceDashboard,
        outputFile: File
    ): File {
        outputFile.parentFile?.mkdirs()
        val summarySheet = listOf(
            listOf("Field", "Value"),
            listOf("Case Name", caseName),
            listOf("Selected Phone", selectedPhone.orEmpty()),
            listOf("Detected Towers", dashboard.totalDetectedTowers.toString()),
            listOf("Verified Locations", dashboard.verifiedTowersCount.toString()),
            listOf("Unverified Locations", dashboard.unverifiedTowersCount.toString()),
            listOf("Unmatched Locations", dashboard.unavailableLocationsCount.toString()),
            listOf("Associated Records", dashboard.totalAssociatedRecords.toString()),
            listOf("Disclaimer", dashboard.disclaimer)
        )
        val towersSheet = buildList {
            add(listOf("Cell ID", "LAC", "TAC", "MCC", "MNC", "Operator", "Tech", "Latitude", "Longitude", "Source", "Status", "Records", "Incoming", "Outgoing", "SMS", "Duration(s)"))
            (dashboard.mappedTowers + dashboard.unmatchedTowers).forEach { t ->
                add(listOf(
                    t.cellId, t.lac.orEmpty(), t.tac.orEmpty(), t.mcc.orEmpty(), t.mnc.orEmpty(),
                    t.operatorName.orEmpty(), t.networkTechnology.orEmpty(),
                    t.latitude?.toString() ?: "N/A", t.longitude?.toString() ?: "N/A",
                    t.coordinateSource.orEmpty(), t.verificationStatus.name,
                    t.totalRecords.toString(), t.incomingCalls.toString(), t.outgoingCalls.toString(),
                    t.smsEvents.toString(), t.totalDurationSeconds.toString()
                ))
            }
        }
        val timelineSheet = buildList {
            add(listOf("Date", "Cell ID", "Phone", "Direction", "Duration(s)", "Source File", "Row"))
            dashboard.timelineEvents.forEach { e ->
                add(listOf(e.dayLabel, e.cellId, e.phoneNumber, e.direction.orEmpty(), e.durationSeconds.toString(), e.sourceFileName, e.originalRowNumber.toString()))
            }
        }

        val sheets = listOf("Summary" to summarySheet, "Towers" to towersSheet, "Timeline" to timelineSheet)
        ZipOutputStream(FileOutputStream(outputFile)).use { zip ->
            putText(zip, "[Content_Types].xml", contentTypes(sheets.size))
            putText(zip, "_rels/.rels", rootRels())
            putText(zip, "xl/workbook.xml", workbookXml(sheets.map { it.first }))
            putText(zip, "xl/_rels/workbook.xml.rels", workbookRels(sheets.size))
            sheets.forEachIndexed { idx, (_, rows) -> putText(zip, "xl/worksheets/sheet${idx + 1}.xml", sheetXml(rows)) }
        }
        return outputFile
    }

    /** Exports mapped towers as a standalone offline KML 2.2 file (discrete pins only, no tracking paths). */
    fun exportKml(
        caseName: String,
        dashboard: TowerIntelligenceDashboard,
        outputFile: File
    ): File {
        outputFile.parentFile?.mkdirs()
        val mapped = dashboard.mappedTowers.filter { it.latitude != null && it.longitude != null }
        val placemarks = mapped.joinToString("\n") { t ->
            val styleId = if (t.verificationStatus.name == "VERIFIED") "verifiedTower" else "unverifiedTower"
            val desc = buildString {
                append("<b>Cell ID:</b> ${esc(t.cellId)}<br/>")
                append("<b>MCC/MNC:</b> ${esc(t.mcc ?: "-")}/${esc(t.mnc ?: "-")}<br/>")
                append("<b>LAC/TAC:</b> ${esc(t.lac ?: "-")}/${esc(t.tac ?: "-")}<br/>")
                if (!t.cgi.isNullOrBlank()) append("<b>CGI:</b> ${esc(t.cgi)}<br/>")
                if (!t.ecgi.isNullOrBlank()) append("<b>ECGI:</b> ${esc(t.ecgi)}<br/>")
                append("<b>Operator:</b> ${esc(t.operatorName ?: "Unknown")} | <b>Tech:</b> ${esc(t.networkTechnology ?: "Unknown")}<br/>")
                append("<b>Status:</b> ${t.verificationStatus.name}<br/>")
                if (!t.coordinateSource.isNullOrBlank()) append("<b>Source:</b> ${esc(t.coordinateSource)}<br/>")
                append("<b>Records:</b> ${t.totalRecords} (In: ${t.incomingCalls}, Out: ${t.outgoingCalls}, SMS: ${t.smsEvents})<br/>")
                append("<b>Duration:</b> ${t.totalDurationSeconds}s | <b>Unique #:</b> ${t.uniqueContactCount}<br/>")
                append("<b>Activity:</b> ${t.firstActivity?.let { dtFmt.format(Date(it)) } ?: "-"} to ${t.lastActivity?.let { dtFmt.format(Date(it)) } ?: "-"}<br/>")
                append("<i>Approximate network tower sector — NOT exact GPS location or continuous tracking.</i>")
            }
            """  <Placemark>
    <name>Cell ${esc(t.cellId)} (${t.totalRecords} recs)</name>
    <styleUrl>#$styleId</styleUrl>
    <description><![CDATA[$desc]]></description>
    <Point><coordinates>${t.longitude},${t.latitude},0</coordinates></Point>
  </Placemark>"""
        }
        val kml = """<?xml version="1.0" encoding="UTF-8"?>
<kml xmlns="http://www.opengis.net/kml/2.2">
<Document>
  <name>Basic CDR Analyzer Pro — ${esc(caseName)} (${mapped.size} Towers)</name>
  <description>Discrete cell tower connection markers only. NOT exact GPS locations or continuous movement paths.</description>
  <Style id="verifiedTower"><IconStyle><color>ff577804</color><scale>1.1</scale></IconStyle></Style>
  <Style id="unverifiedTower"><IconStyle><color>ff0677d9</color><scale>1.0</scale></IconStyle></Style>
$placemarks
</Document>
</kml>"""
        outputFile.writeText(kml, Charsets.UTF_8)
        return outputFile
    }

    /** Exports a self-contained 100% offline Interactive HTML Map file (zero external CDNs). */
    fun exportInteractiveHtmlMap(
        caseName: String,
        dashboard: TowerIntelligenceDashboard,
        outputFile: File
    ): File {
        outputFile.parentFile?.mkdirs()
        fun j(s: String?): String = "\"" + (s ?: "").replace("\\", "\\\\").replace("\"", "\\\"").replace("<", "\\u003c").replace("\n", " ").replace("\r", " ") + "\""
        val mappedJson = dashboard.mappedTowers.filter { it.latitude != null && it.longitude != null }.joinToString(",") { t ->
            """{"compositeKey":${j(t.compositeKey)},"cellId":${j(t.cellId)},"mcc":${j(t.mcc)},"mnc":${j(t.mnc)},"lac":${j(t.lac)},"tac":${j(t.tac)},"operatorName":${j(t.operatorName)},"tech":${j(t.networkTechnology)},"lat":${t.latitude},"lon":${t.longitude},"source":${j(t.coordinateSource)},"status":${j(t.verificationStatus.name)},"total":${t.totalRecords},"inc":${t.incomingCalls},"out":${t.outgoingCalls},"sms":${t.smsEvents},"dur":${t.totalDurationSeconds},"uniqueContacts":${t.uniqueContactCount},"first":${t.firstActivity ?: "null"},"last":${t.lastActivity ?: "null"}}"""
        }
        val unmatchedJson = dashboard.unmatchedTowers.joinToString(",") { t ->
            """{"compositeKey":${j(t.compositeKey)},"cellId":${j(t.cellId)},"lac":${j(t.lac)},"tac":${j(t.tac)},"operatorName":${j(t.operatorName)},"total":${t.totalRecords}}"""
        }
        val eventsJson = dashboard.timelineEvents.take(1000).joinToString(",") { e ->
            """{"towerKey":${j(e.towerCompositeKey)},"cellId":${j(e.cellId)},"phone":${j(e.phoneNumber)},"dir":${j(e.direction)},"dur":${e.durationSeconds},"ts":${e.timestamp ?: "null"},"file":${j(e.sourceFileName)},"row":${e.originalRowNumber}}"""
        }
        val html = """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8"/><meta name="viewport" content="width=device-width,initial-scale=1.0"/>
<title>Interactive Tower Map — ${esc(caseName)}</title>
<style>
*{box-sizing:border-box;margin:0;padding:0;font-family:system-ui,-apple-system,Segoe UI,Roboto,Arial,sans-serif}
body{background:#f3faf6;color:#0f241c}
header{background:linear-gradient(120deg,#10b981,#047857,#064e3b);color:#fff;padding:14px 18px;display:flex;justify-content:space-between;flex-wrap:wrap;gap:8px}
.warn{background:#fffbeb;border-bottom:1px solid #fde68a;color:#b45309;padding:8px 18px;font-size:12px;font-weight:600}
.bar{display:flex;gap:8px;padding:10px 16px;background:#fff;border-bottom:1px solid #d5e8de;flex-wrap:wrap}
input,select,button{padding:6px 10px;border-radius:8px;border:1px solid #b7e4c7;font-size:12px;background:#fff;color:#064e3b}
button{cursor:pointer;font-weight:700}button.active{background:#047857;color:#fff}
.layout{display:grid;grid-template-columns:1.6fr 1fr;gap:12px;padding:12px 16px}@media(max-width:900px){.layout{grid-template-columns:1fr}}
.card{background:#fff;border:1px solid #d5e8de;border-radius:14px;padding:12px;display:flex;flex-direction:column;gap:8px}
.map-wrap{position:relative;height:430px;border-radius:12px;overflow:hidden;border:1px solid #b7e4c7;background:#eaf7f0}
.map-wrap.sat{background:#0d2b22}canvas{width:100%;height:100%;display:block;cursor:grab}
.ctrls{position:absolute;right:10px;bottom:10px;display:flex;flex-direction:column;gap:4px}.ctrls button{width:32px;height:32px}
.badge{font-size:10px;font-weight:800;padding:2px 6px;border-radius:6px}.ok{background:#d1fae5;color:#065f46}.unv{background:#fef3c7;color:#92400e}
.tbl{max-height:240px;overflow:auto;border:1px solid #e2efe8;border-radius:10px}
table{width:100%;border-collapse:collapse;font-size:11.5px}th{background:#ecfdf5;padding:6px;text-align:left;position:sticky;top:0}td{padding:5px 6px;border-bottom:1px solid #edf5f0}tr.hl{background:#d1fae5}tr:hover{background:#f0fdf4;cursor:pointer}
</style>
</head>
<body>
<header><div><h1 style="font-size:17px">Interactive Tower Map — ${esc(caseName)}</h1><div style="font-size:11px;color:#d1fae5">100% Offline • Basic CDR Analyzer Pro</div></div><div id="kpi" style="font-size:12px;font-weight:700"></div></header>
<div class="warn">⚠ Approximate network tower sectors only — NOT exact GPS location or proof of continuous physical movement.</div>
<div class="bar"><input id="q" placeholder="Search Cell ID / Operator..." oninput="render()"/><select id="st" onchange="render()"><option value="">All Status</option><option>VERIFIED</option><option>UNVERIFIED</option></select><button id="sb" onclick="sat=!sat;document.getElementById('mw').classList.toggle('sat',sat);this.textContent=sat?'Satellite':'Standard';draw()">Standard</button><button onclick="zoom=1;px=0;py=0;draw()">Reset</button></div>
<div class="layout"><div class="card"><div class="map-wrap" id="mw"><canvas id="cv"></canvas><div class="ctrls"><button onclick="zoom=Math.min(6,zoom*1.25);draw()">+</button><button onclick="zoom=Math.max(0.7,zoom/1.25);draw()">−</button></div></div></div><div class="card" id="det"></div></div>
<div style="padding:0 16px 16px;display:grid;gap:12px"><div class="card"><h3>Synchronized Timeline</h3><div class="tbl" id="tl"></div></div><div class="card" id="um"></div></div>
<script>
const DATA={mapped:[$mappedJson],unmatched:[$unmatchedJson],events:[$eventsJson]};
let sel=DATA.mapped[0]?.compositeKey||null,sat=false,zoom=1,px=0,py=0,hits=[];
const esc=s=>String(s??'').replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;');
const fmt=t=>t?new Date(t).toISOString().replace('T',' ').slice(0,19):'-';
function filt(){const q=(document.getElementById('q').value||'').toLowerCase(),st=document.getElementById('st').value;return DATA.mapped.filter(t=>(!st||t.status===st)&&(!q||t.cellId.toLowerCase().includes(q)||(t.operatorName||'').toLowerCase().includes(q)));}
function draw(){const list=filt(),cv=document.getElementById('cv'),dpr=window.devicePixelRatio||1,rc=cv.getBoundingClientRect();cv.width=Math.max(100,rc.width*dpr);cv.height=Math.max(100,rc.height*dpr);const c=cv.getContext('2d');c.scale(dpr,dpr);const w=rc.width,h=rc.height;c.fillStyle=sat?'#0d2b22':'#eaf7f0';c.fillRect(0,0,w,h);c.strokeStyle=sat?'rgba(255,255,255,.08)':'rgba(4,120,87,.12)';for(let i=1;i<6;i++){c.beginPath();c.moveTo(w*i/6,0);c.lineTo(w*i/6,h);c.stroke();c.beginPath();c.moveTo(0,h*i/6);c.lineTo(w,h*i/6);c.stroke();}hits=[];if(!list.length){c.fillStyle=sat?'#fff':'#064e3b';c.textAlign='center';c.fillText('Tower Location Not Available',w/2,h/2);return;}const mLa=Math.min(...list.map(t=>t.lat)),xLa=Math.max(...list.map(t=>t.lat)),mLo=Math.min(...list.map(t=>t.lon)),xLo=Math.max(...list.map(t=>t.lon)),ls=Math.max(0.002,xLa-mLa),los=Math.max(0.002,xLo-mLo),pad=40;list.forEach(t=>{const x=w/2+((pad+(t.lon-mLo)/los*(w-pad*2))-w/2)*zoom+px,y=h/2+((pad+(1-(t.lat-mLa)/ls)*(h-pad*2))-h/2)*zoom+py,col=t.status==='VERIFIED'?'#047857':'#d97706',isS=t.compositeKey===sel,r=Math.min(18,8+Math.min(9,t.total));c.beginPath();c.arc(x,y,r*1.8,0,Math.PI*2);c.fillStyle=col;c.globalAlpha=isS?.34:.16;c.fill();c.globalAlpha=1;c.beginPath();c.arc(x,y,isS?r+2:r*.75,0,Math.PI*2);c.fillStyle=col;c.fill();c.beginPath();c.arc(x,y,r*.28,0,Math.PI*2);c.fillStyle='#fff';c.fill();if(isS||zoom>=1.3||list.length<=12){c.fillStyle=sat?'#fff':'#064e3b';c.font='bold 10px sans-serif';c.textAlign='center';c.fillText(t.cellId,x,y+r+12);}hits.push({x,y,r:24,key:t.compositeKey});});}
function render(){const list=filt();document.getElementById('kpi').textContent='Mapped: '+list.length+' • Unmatched: '+DATA.unmatched.length+' • Events: '+DATA.events.length;const t=list.find(x=>x.compositeKey===sel)||list[0];document.getElementById('det').innerHTML=t?'<div style="display:flex;justify-content:space-between"><h3>Cell '+esc(t.cellId)+'</h3><span class="badge '+(t.status==='VERIFIED'?'ok':'unv')+'">'+t.status+'</span></div><div>MCC/MNC: '+esc(t.mcc||'-')+'/'+esc(t.mnc||'-')+' • LAC: '+esc(t.lac||'-')+' • TAC: '+esc(t.tac||'-')+'</div><div>Operator: <b>'+esc(t.operatorName||'Unknown')+'</b> • Tech: <b>'+esc(t.tech||'Unknown')+'</b></div><div style="color:#047857;font-weight:700">'+t.lat.toFixed(5)+', '+t.lon.toFixed(5)+'</div><div>Records: <b>'+t.total+'</b> (In:'+t.inc+', Out:'+t.out+', SMS:'+t.sms+') • Dur: '+t.dur+'s</div><div>Activity: '+fmt(t.first)+' → '+fmt(t.last)+'</div>':'<p>No mapped towers.</p>';document.getElementById('tl').innerHTML='<table><tr><th>Time</th><th>Cell</th><th>Phone</th><th>Dir</th><th>Dur</th><th>Ref</th></tr>'+DATA.events.slice(0,250).map(e=>'<tr class="'+(e.towerKey===sel?'hl':'')+'" onclick="sel=\''+esc(e.towerKey)+'\';render()"><td>'+fmt(e.ts)+'</td><td><b>'+esc(e.cellId)+'</b></td><td>'+esc(e.phone)+'</td><td>'+esc(e.dir)+'</td><td>'+e.dur+'s</td><td>'+esc(e.file)+' #'+e.row+'</td></tr>').join('')+'</table>';document.getElementById('um').innerHTML='<h3>Unmatched Towers (Tower Location Not Available): '+DATA.unmatched.length+'</h3>';draw();}
const cv=document.getElementById('cv');let dr=false,sx=0,sy=0,mv=false;cv.onmousedown=e=>{dr=true;mv=false;sx=e.clientX;sy=e.clientY;};window.onmousemove=e=>{if(!dr)return;const dx=e.clientX-sx,dy=e.clientY-sy;if(Math.abs(dx)>3||Math.abs(dy)>3)mv=true;px+=dx;py+=dy;sx=e.clientX;sy=e.clientY;draw();};window.onmouseup=()=>dr=false;cv.onclick=e=>{if(mv)return;const rc=cv.getBoundingClientRect(),h=hits.find(x=>Math.hypot(e.clientX-rc.left-x.x,e.clientY-rc.top-x.y)<=x.r);if(h){sel=h.key;render();}};render();
</script>
</body>
</html>"""
        outputFile.writeText(html, Charsets.UTF_8)
        return outputFile
    }

    private fun putText(zip: ZipOutputStream, name: String, text: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(text.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun esc(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun colRef(index: Int): String {
        var i = index
        val sb = StringBuilder()
        while (i >= 0) {
            sb.insert(0, ('A' + (i % 26)))
            i = (i / 26) - 1
        }
        return sb.toString()
    }

    private fun contentTypes(count: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        for (i in 1..count) append("""<Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
        append("</Types>")
    }

    private fun rootRels(): String =
        """<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>"""

    private fun workbookXml(names: List<String>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>""")
        names.forEachIndexed { idx, n -> append("""<sheet name="${esc(n)}" sheetId="${idx + 1}" r:id="rId${idx + 1}"/>""") }
        append("</sheets></workbook>")
    }

    private fun workbookRels(count: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..count) append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
        append("</Relationships>")
    }

    private fun sheetXml(rows: List<List<String>>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        rows.forEachIndexed { r, row ->
            append("""<row r="${r + 1}">""")
            row.forEachIndexed { c, cell ->
                append("""<c r="${colRef(c)}${r + 1}" t="inlineStr"><is><t>${esc(cell)}</t></is></c>""")
            }
            append("</row>")
        }
        append("</sheetData></worksheet>")
    }
}
