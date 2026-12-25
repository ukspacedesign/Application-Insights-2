package com.example.jobtracker

import android.app.*
import android.os.Bundle
import android.view.View
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.content.Intent
import android.net.Uri
import android.text.Html
import java.net.URL
import java.net.HttpURLConnection
import kotlin.concurrent.thread

class MainActivity : Activity() {
    data class Job(val id:String=UUID.randomUUID().toString(), val company:String="", val specialism:String="", val length:String="", val date:String=LocalDate.now().toString(), val deadline:String="", val assessment:Boolean=false, val done:Boolean=false, val cv:String="", val screening:Boolean=false, val cover:Boolean=false, val centre:Boolean=false)
    private val jobs=mutableListOf<Job>()
    private lateinit var root:LinearLayout
    private var dark=false
    private var period=0
    private var current="dashboard"
    private var opportunities=mutableListOf<Opp>()
    private var sort="Company"
    private var savedOnly=false
    private data class Opp(val id:String,val company:String,val title:String,val location:String,val description:String,val url:String,val deadline:String="",val pay:String="Not specified",val degree:String="Not specified",val length:String="Not specified",val type:String="Other")
    private val favorites get()=prefs.getStringSet("favorites",emptySet())!!.toMutableSet()
    private val bg get()=if(dark) 0xff111827.toInt() else 0xfff2f5fa.toInt()
    private val fg get()=if(dark) 0xfff1f5f9.toInt() else 0xff17253b.toInt()
    private val surface get()=if(dark) 0xff253247.toInt() else Color.WHITE
    private val accent get()=if(dark) 0xff5eead4.toInt() else 0xff087e82.toInt()
    private fun shape(color:Int, radius:Int=16)=GradientDrawable().apply { setColor(color); cornerRadius=dp(radius).toFloat() }
    private fun toggleTheme() { dark=!dark; prefs.edit().putBoolean("dark",dark).apply(); when(current) { "opps" -> oppPage(false); "saved" -> oppPage(true); "list" -> list(); else -> dashboard() } }
    private fun nav() {
        val r=LinearLayout(this); root.addView(r)
        listOf("Home" to { dashboard() },"Jobs" to { oppPage(false) },"Saved" to { oppPage(true) }).forEach { (name,fn) ->
            val b=Button(this).apply { text=name; isAllCaps=false; setTextColor(Color.WHITE); background=shape(accent); setOnClickListener { fn() } }; r.addView(b,LinearLayout.LayoutParams(0,dp(48),1f).apply { setMargins(dp(2),0,dp(2),0) })
        }
    }
    private val prefs get()=getSharedPreferences("tracker", MODE_PRIVATE)
    override fun onCreate(savedInstanceState:Bundle?) { super.onCreate(savedInstanceState); dark=prefs.getBoolean("dark",false); load(); loadOpps(); dashboard() }
    private fun load() {
        val a=JSONArray(prefs.getString("jobs","[]")); jobs.clear()
        for(i in 0 until a.length()) { val o=a.getJSONObject(i); jobs.add(Job(o.getString("id"),o.getString("company"),o.getString("specialism"),o.getString("length"),o.getString("date"),o.optString("deadline"),o.optBoolean("assessment"),o.optBoolean("done"),o.optString("cv"),o.optBoolean("screening"),o.optBoolean("cover"),o.optBoolean("centre"))) }
    }
    private fun save() {
        val a=JSONArray(); jobs.forEach { j -> a.put(JSONObject().apply { put("id",j.id); put("company",j.company); put("specialism",j.specialism); put("length",j.length); put("date",j.date); put("deadline",j.deadline); put("assessment",j.assessment); put("done",j.done); put("cv",j.cv); put("screening",j.screening); put("cover",j.cover); put("centre",j.centre) }) }; prefs.edit().putString("jobs",a.toString()).apply()
    }
    private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
    private fun page(title:String) {
        val scroll=ScrollView(this); root=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(16),dp(16),dp(16),dp(24)) }; root.setBackgroundColor(bg); scroll.setBackgroundColor(bg); scroll.addView(root); setContentView(scroll)
        label(title,28f).apply { setTypeface(null,android.graphics.Typeface.BOLD) }
        nav()
    }
    private fun label(s:String, size:Float=16f):TextView { val t=TextView(this).apply { text=s; textSize=size; setTextColor(fg); setPadding(0,dp(7),0,dp(7)) }; root.addView(t); return t }
    private fun button(s:String, action:()->Unit) { root.addView(Button(this).apply { text=s; isAllCaps=false; setTextColor(Color.WHITE); background=shape(accent); setOnClickListener { action() } }) }
    private fun dashboard() {
        current="dashboard"; page("Job application tracker"); button(if(dark) "Switch to light mode" else "Switch to dark mode") { toggleTheme() }; button("+ Add application") { edit(null) }; button("All applications") { list() }
        chart(); val n=jobs.size; val today=LocalDate.now(); val screens=jobs.count { it.screening }; val centres=jobs.count { it.centre }
        fun ratio(a:Int,b:Int)=if(b==0) "N/A" else "%.2f".format(java.util.Locale.UK,a.toDouble()/b)
        fun age(j:Job)=ChronoUnit.DAYS.between(LocalDate.parse(j.date),today)
        label("Overview",22f); label("Total applications: $n"); label("With cover letters: ${jobs.count { it.cover }}"); label("With assessments: ${jobs.count { it.assessment }}"); label("Assessments left: ${jobs.count { it.assessment && !it.done }}")
        label("Application freshness",22f)
        for(w in 1..4) label("Last $w week${if(w==1) "" else "s"}: ${jobs.count { age(it) in 0L..(w*7L) }}")
        label("Older than 4 weeks: ${jobs.count { age(it)>28 }}")
        label("Conversion",22f); label("Screening calls: $screens"); label("Assessment centres / applications: $centres / $n (${if(n==0) "N/A" else "%.1f%%".format(java.util.Locale.UK,100.0*centres/n)})")
        val recent=jobs.filter { val d=LocalDate.parse(it.date); !d.isBefore(today.minusMonths(1)) && !d.isAfter(today) }
        label("Applications per screening call (last month): ${ratio(recent.size,recent.count { it.screening })}"); label("Applications per screening call (overall): ${ratio(n,screens)}")
        val by=jobs.groupBy { it.specialism.trim().lowercase() }; val max=by.values.maxOfOrNull { group -> group.count { it.screening } } ?: 0
        label("Most successful specialism: ${if(max==0) "N/A" else by.filterValues { group -> group.count { it.screening }==max }.values.joinToString { it.first().specialism } + " ($max calls)"}")
        label("Applications by specialism",22f); by.values.sortedByDescending { it.size }.forEach { label("${it.first().specialism}: ${it.size}") }
        label("Applications by contract length",22f); jobs.groupBy { it.length.trim().lowercase() }.values.sortedByDescending { it.size }.forEach { label("${it.first().length}: ${it.size}") }
    }
    private fun list() { current="list"; page("Applications"); button("Dashboard") { dashboard() }; button("+ Add application") { edit(null) }; if(jobs.isEmpty()) label("No applications yet.")
        jobs.sortedByDescending { it.date }.forEach { j -> button("${j.company} · ${j.specialism}\n${j.date} · ${j.length}") { edit(j) } }
    }
    private fun field(name:String, value:String):EditText { label(name); return EditText(this).apply { setText(value); setSingleLine(true); root.addView(this) } }
    private fun check(name:String, value:Boolean):CheckBox=CheckBox(this).apply { text=name; isChecked=value; root.addView(this) }
    private fun dateField(name:String, value:String):Button { label(name); val b=Button(this); b.text=value.ifEmpty { "Select date" }; b.tag=value; root.addView(b); b.setOnClickListener { val d=try { LocalDate.parse(b.tag as String) } catch(e:Exception) { LocalDate.now() }; DatePickerDialog(this,{ _,y,m,day -> val chosen=LocalDate.of(y,m+1,day).toString(); b.tag=chosen; b.text=chosen },d.year,d.monthValue-1,d.dayOfMonth).show() }; return b }
    private fun edit(old:Job?, draft:Job?=null) {
        val j=old ?: draft ?: Job(); page(if(old==null) "New application" else "Edit application")
        val company=field("Company",j.company); val spec=field("Specialism",j.specialism); val length=field("Contract length (e.g. 6 months)",j.length); val date=dateField("Application date",j.date); val deadline=dateField("Application deadline (optional)",j.deadline); val cv=field("CV version / filename",j.cv)
        val assessment=check("Assessment required",j.assessment); val done=check("Assessment completed",j.done); val screen=check("Screening call",j.screening); val cover=check("Cover letter used",j.cover); val centre=check("Assessment centre",j.centre)
        button("Save application") {
            if(company.text.isBlank() || spec.text.isBlank() || length.text.isBlank()) { Toast.makeText(this,"Enter company, specialism and contract length",Toast.LENGTH_LONG).show(); return@button }
            val updated=j.copy(company=company.text.toString().trim(),specialism=spec.text.toString().trim(),length=length.text.toString().trim(),date=date.tag as String,deadline=deadline.tag as String,cv=cv.text.toString().trim(),assessment=assessment.isChecked,done=assessment.isChecked && done.isChecked,screening=screen.isChecked,cover=cover.isChecked,centre=centre.isChecked)
            jobs.removeAll { it.id==j.id }; jobs.add(updated); save(); dashboard()
        }
        if(old!=null) button("Delete application") { AlertDialog.Builder(this).setMessage("Delete this application?").setNegativeButton("Cancel",null).setPositiveButton("Delete") { _,_ -> jobs.removeAll { it.id==old.id }; save(); list() }.show() }
        button("Cancel") { if(old==null) dashboard() else list() }
    }

    private fun chart() {
        label("Cumulative applications",21f)
        val row=LinearLayout(this); root.addView(row)
        listOf("All time","90 days","30 days").forEachIndexed { i, name ->
            row.addView(Button(this).apply { text=name; isAllCaps=false; setTextColor(fg); background=shape(surface); setOnClickListener { period=i; dashboard() } },LinearLayout.LayoutParams(0,dp(48),1f))
        }
        val today=LocalDate.now(); val start=when(period) { 1 -> today.minusDays(89); 2 -> today.minusDays(29); else -> jobs.minOfOrNull { LocalDate.parse(it.date) } ?: today }
        val days=ChronoUnit.DAYS.between(start,today).coerceAtLeast(1).toInt()
        val dates=jobs.map { LocalDate.parse(it.date) }.filter { !it.isAfter(today) }
        val base=dates.count { it.isBefore(start) }; val points=(0..days).map { d -> dates.count { !it.isAfter(start.plusDays(d.toLong())) } }
        val max=(points.maxOrNull() ?: 0).coerceAtLeast(1)
        val chart=object:View(this) {
            val paint=Paint(Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(c:Canvas) { super.onDraw(c); val left=dp(30).toFloat(); val top=dp(18).toFloat(); val right=width-dp(12).toFloat(); val bottom=height-dp(25).toFloat()
                paint.color=surface; c.drawRoundRect(0f,0f,width.toFloat(),height.toFloat(),dp(14).toFloat(),dp(14).toFloat(),paint)
                paint.color=fg; paint.textSize=dp(10).toFloat(); c.drawText("$max",dp(4).toFloat(),top+dp(4),paint); c.drawText("0",dp(8).toFloat(),bottom,paint)
                paint.strokeWidth=1f; c.drawLine(left,bottom,right,bottom,paint)
                paint.color=accent; paint.strokeWidth=dp(3).toFloat()
                for(i in 1 until points.size) { val x1=left+(right-left)*(i-1)/days; val x2=left+(right-left)*i/days; val y1=bottom-(bottom-top)*points[i-1]/max; val y2=bottom-(bottom-top)*points[i]/max; c.drawLine(x1,y1,x2,y2,paint) }
                paint.color=fg; paint.textSize=dp(10).toFloat(); c.drawText(start.toString(),left,height-dp(6).toFloat(),paint); val t=today.toString(); c.drawText(t,right-paint.measureText(t),height-dp(6).toFloat(),paint)
            }
        }; root.addView(chart,LinearLayout.LayoutParams(-1,dp(190)))
        label("${points.lastOrNull() ?: 0} applications to date" + if(base>0) " · $base before this period" else "",13f)
    }
    private fun loadOpps() {
        try { val a=JSONArray(prefs.getString("opps","[]")); opportunities.clear(); for(i in 0 until a.length()) { val o=a.getJSONObject(i); opportunities.add(Opp(o.getString("id"),o.getString("company"),o.getString("title"),o.optString("location"),o.optString("description"),o.optString("url"),o.optString("deadline"),o.optString("pay","Not specified"),o.optString("degree","Not specified"),o.optString("length","Not specified"),o.optString("type","Other"))) } } catch (_:Exception) {}
    }
    private fun saveOpps() { val a=JSONArray(); opportunities.forEach { o -> a.put(JSONObject().apply { put("id",o.id); put("company",o.company); put("title",o.title); put("location",o.location); put("description",o.description); put("url",o.url); put("deadline",o.deadline); put("pay",o.pay); put("degree",o.degree); put("length",o.length); put("type",o.type) }) }; prefs.edit().putString("opps",a.toString()).apply() }
    private fun boards() = prefs.getString("boards","stripe,figma,databricks") ?: ""
    private fun configureBoards() {
        val input=EditText(this).apply { setText(boards()); hint="Company board tokens, comma separated" }
        AlertDialog.Builder(this).setTitle("Company job boards").setMessage("Enter Greenhouse board tokens (the part after boards.greenhouse.io/). Only public boards are supported.").setView(input).setNegativeButton("Cancel",null).setPositiveButton("Save") { _,_ -> prefs.edit().putString("boards",input.text.toString()).apply(); oppPage(false) }.show()
    }
    private fun refresh() {
        val tokens=boards().split(',').map { it.trim() }.filter { it.matches(Regex("[a-zA-Z0-9_-]+")) }.distinct()
        Toast.makeText(this,"Refreshing public job boards…",Toast.LENGTH_SHORT).show()
        thread {
            val result=mutableListOf<Opp>(); var failed=0
            for(token in tokens) try {
                val conn=URL("https://boards-api.greenhouse.io/v1/boards/$token/jobs?content=true").openConnection() as HttpURLConnection
                conn.connectTimeout=15000; conn.readTimeout=20000
                val text=try { conn.inputStream.bufferedReader().use { it.readText() } } finally { conn.disconnect() }
                val a=JSONObject(text).getJSONArray("jobs")
                for(i in 0 until a.length()) { val j=a.getJSONObject(i); val title=j.optString("title"); val desc=Html.fromHtml(j.optString("content"),Html.FROM_HTML_MODE_COMPACT).toString(); val combined=(title+" "+desc).lowercase()
                    if(!Regex("graduate|internship|intern\\b|placement|trainee|early career|new grad|apprentice|year in industry").containsMatchIn(title.lowercase())) continue
                    val type=when { combined.contains("graduate scheme") || combined.contains("graduate program") || combined.contains("new grad") -> "Graduate scheme"; combined.contains("year in industry") || combined.contains("placement") -> "Placement"; combined.contains("intern") -> "Internship"; else -> "Other" }
                    val degree=when { combined.contains("computer science") -> "Computer science mentioned"; combined.contains("engineering") -> "Engineering mentioned"; else -> "Not specified" }
                    val length=Regex("\\b\\d{1,2}\\s*(?:-\\s*)?months?\\b",RegexOption.IGNORE_CASE).find(desc)?.value ?: "Not specified"
                    val pay=Regex("(?:£|\\$|€)\\s*[\\d,]+(?:\\.\\d+)?(?:\\s*(?:-|–|to)\\s*(?:£|\\$|€)?\\s*[\\d,]+)?").find(desc)?.value ?: "Not specified"
                    val url=j.optString("absolute_url"); if(!url.startsWith("https://")) continue
                    result.add(Opp("$token:${j.optString("id")}",token,title,j.optJSONObject("location")?.optString("name") ?: "",desc,url,"",pay,degree,length,type))
                }
            } catch (_:Exception) { failed++ }
            runOnUiThread { if(failed<tokens.size) { val retained=opportunities.filter { it.id in favorites && result.none { fresh -> fresh.id==it.id } }; opportunities=result; opportunities.addAll(retained); saveOpps() }; Toast.makeText(this,"Found ${result.size} opportunities; $failed boards failed",Toast.LENGTH_LONG).show(); if(current=="opps" || current=="saved") oppPage(current=="saved") }
        }
    }
    private fun oppPage(saved:Boolean) {
        savedOnly=saved; current=if(saved) "saved" else "opps"; page(if(saved) "Saved opportunities" else "Opportunities")
        if(!saved) { button("Refresh opportunities") { refresh() }; button("Configure company boards") { configureBoards() } }
        label("Sort: $sort"); button("Change sort") { val choices=arrayOf("Company","Degree","Contract length","Opportunity type","Deadline","Pay"); AlertDialog.Builder(this).setItems(choices) { _,i -> sort=choices[i]; oppPage(saved) }.show() }
        val fav=favorites; val list=opportunities.filter { !saved || it.id in fav }.sortedBy { when(sort) { "Degree" -> it.degree; "Contract length" -> it.length; "Opportunity type" -> it.type; "Deadline" -> it.deadline.ifEmpty { "zzz" }; "Pay" -> it.pay; else -> it.company } }
        if(list.isEmpty()) label(if(saved) "No saved opportunities yet." else "No opportunities cached. Configure boards and refresh.")
        list.forEach { o -> button("${o.title} · ${o.company}\n${o.type} · ${o.location}") { oppDetail(o) } }
    }
    private fun oppDetail(o:Opp) {
        current="detail"; page(o.title); label(o.company,22f); label("${o.type} · ${o.location}"); label("Degree: ${o.degree} (inferred from description)"); label("Contract: ${o.length}"); label("Pay: ${o.pay}"); label("Deadline: ${o.deadline.ifEmpty { "Not specified" }}"); label(o.description)
        button("Open company listing") { try { startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(o.url))) } catch (_:Exception) { Toast.makeText(this,"No browser available",Toast.LENGTH_SHORT).show() } }
        button(if(o.id in favorites) "Remove from saved" else "Save opportunity") { val f=favorites; if(!f.add(o.id)) f.remove(o.id); prefs.edit().putStringSet("favorites",f).apply(); oppDetail(o) }
        button("Applied – prefill tracker") { edit(null,Job(company=o.company,specialism=o.title,length=o.length,deadline=o.deadline)) }
        button("Back to opportunities") { oppPage(false) }
    }
}
