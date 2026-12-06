package com.adri.homelauncher

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.content.Context
import android.app.WallpaperManager
import android.widget.*
import kotlin.math.max
import kotlin.math.min

class MainActivity : Activity() {
    private val hostId = 4312
    private lateinit var host: AppWidgetHost
    private lateinit var manager: AppWidgetManager
    private lateinit var root: FrameLayout
    private lateinit var homeLayer: FrameLayout
    private lateinit var drawerLayer: LinearLayout
    private lateinit var appGrid: android.widget.GridLayout
    private lateinit var search: EditText
    private var drawerOpen = false
    private var widgetMode = false
    private var apps = listOf<AppInfo>()
    private val dark = Color.rgb(21,22,34)
    private val prefs by lazy { getSharedPreferences("home", MODE_PRIVATE) }
    data class AppInfo(val label: String, val pkg: String, val activity: String, val icon: android.graphics.drawable.Drawable, val last: Long)

    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); host=AppWidgetHost(this,hostId); manager=AppWidgetManager.getInstance(this); host.startListening(); refreshApps(); build(); applyWallpaper() }
    override fun onDestroy(){ super.onDestroy(); try{host.stopListening()}catch(_:Exception){} }

    private fun bg(c:Int, radius:Float=22f)=GradientDrawable().apply{setColor(c);cornerRadius=radius}
    private fun text(s:String,size:Float=16f,color:Int=Color.WHITE)=TextView(this).apply{text=s;textSize=size;setTextColor(color);gravity=Gravity.CENTER_VERTICAL}
    private fun button(s:String, action:()->Unit)=Button(this).apply{text=s;setOnClickListener{action()}}
    private fun build(){
        root=FrameLayout(this).apply{setBackgroundColor(dark)}
        homeLayer=FrameLayout(this).apply{setBackgroundColor(dark)}
        root.addView(homeLayer,FrameLayout.LayoutParams(-1,-1))
        homeLayer.setOnLongClickListener { showHomeMenu(); true }
        homeLayer.setOnTouchListener(object:View.OnTouchListener{
            var sy=0f; var sx=0f
            override fun onTouch(v:View,e:MotionEvent):Boolean{when(e.action){MotionEvent.ACTION_DOWN->{sy=e.rawY;sx=e.rawX};MotionEvent.ACTION_UP->{val dy=sy-e.rawY; if(dy>100 && !drawerOpen){showDrawer(false);return true}; if(dy< -120 && drawerOpen){showHome();return true}; if(kotlin.math.abs(e.rawX-sx)>130){cycleWallpaper()}}};return false}
        })
        addSavedWidgets(homeLayer,"home")
        addPinnedApps()
        val drawerButton=TextView(this).apply{text="⌃";textSize=32f;gravity=Gravity.CENTER;setTextColor(Color.WHITE);background=bg(0x66333355);setOnClickListener{showDrawer(false)}}
        homeLayer.addView(drawerButton,FrameLayout.LayoutParams(64,54,Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply{bottomMargin=22})
        setContentView(root)
    }
    private fun addSavedWidgets(layer:FrameLayout,dest:String){
        val keys=prefs.all.keys.filter{it.startsWith("widget_dest_")}; for(k in keys){val id=k.removePrefix("widget_dest_").toIntOrNull()?:continue;if(prefs.getString(k,"")!=dest)continue;try{val info=manager.getAppWidgetInfo(id)?:continue;val v=host.createView(this,id,info);v.setAppWidget(id,info);v.setOnLongClickListener{showWidgetOptions(v,id,dest);true};v.setOnTouchListener(WidgetTouch(v,id,dest));val d=resources.displayMetrics.density;val w=max(140,(info.minWidth*d).toInt());val h=max(100,(info.minHeight*d).toInt());layer.addView(v,FrameLayout.LayoutParams(w,h).apply{leftMargin=prefs.getInt("x_${dest}_$id",24);topMargin=prefs.getInt("y_${dest}_$id",140)})}catch(_:Exception){}}
    }
    private fun addPinnedApps(){
        val keys=(0..2).map{prefs.getString("fav$it","")?:""}
        val row=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER}
        for(k in keys){ if(k.isBlank()) continue; val app=apps.firstOrNull{it.pkg==k} ?: continue; row.addView(appChip(app),LinearLayout.LayoutParams(76,90)) }
        if(row.childCount>0) homeLayer.addView(row,FrameLayout.LayoutParams(-1,100,Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply{bottomMargin=84})
    }
    private fun appChip(a:AppInfo)=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;setOnClickListener{launch(a)};addView(ImageView(this@MainActivity).apply{setImageDrawable(a.icon)},LinearLayout.LayoutParams(48,48));addView(text(a.label,10f).apply{gravity=Gravity.CENTER;maxLines=1})}

    private fun refreshApps(){
        val pm=packageManager; val intent=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION") val list=pm.queryIntentActivities(intent,0)
        apps=list.mapNotNull{ri->try{val ai=ri.activityInfo; AppInfo(ri.loadLabel(pm).toString(),ai.packageName,ai.name,ri.loadIcon(pm),prefs.getLong("used_${ai.packageName}",0))}catch(_:Exception){null}}.distinctBy{it.pkg+it.activity}
        if(::appGrid.isInitialized) fillGrid(search.text.toString())
    }
    private fun launch(a:AppInfo){try{startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClassName(a.pkg,a.activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));prefs.edit().putLong("used_${a.pkg}",System.currentTimeMillis()).apply()}catch(_:Exception){}}
    private fun showDrawer(widgets:Boolean){
        drawerOpen=true; widgetMode=widgets
        if(::drawerLayer.isInitialized)root.removeView(drawerLayer)
        drawerLayer=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(16,24,16,16);setBackgroundColor(0xFF171927.toInt())}
        val top=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
        search=EditText(this).apply{hint="Buscar aplicaciones";setTextColor(Color.WHITE);setHintTextColor(0xFFAAAAAA.toInt());singleLine=true;setBackground(bg(0xFF292B3E.toInt(),40f));setPadding(18,4,18,4);addTextChangedListener(SimpleWatcher{fillGrid(it)})}
        top.addView(search,LinearLayout.LayoutParams(0,52,1f));top.addView(button("⚙"){startActivity(Intent(this,SettingsActivity::class.java))},LinearLayout.LayoutParams(56,52));drawerLayer.addView(top)
        val actions=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER}
        actions.addView(button("Apps A-Z"){widgetMode=false;fillGrid(search.text.toString())},LinearLayout.LayoutParams(0,48,1f))
        actions.addView(button("Widgets"){widgetMode=true;fillWidgets()},LinearLayout.LayoutParams(0,48,1f))
        actions.addView(button("＋ Archivo"){pickFile()},LinearLayout.LayoutParams(0,48,1f));drawerLayer.addView(actions)
        val scroll=ScrollView(this);appGrid=android.widget.GridLayout(this).apply{columnCount=prefs.getInt("drawer_cols",4)};scroll.addView(appGrid);drawerLayer.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        drawerLayer.setOnLongClickListener{showHomeMenu();true}; val du=prefs.getString("wall_drawer",null); if(du!=null)try{contentResolver.openInputStream(Uri.parse(du))?.use{drawerLayer.background=android.graphics.drawable.Drawable.createFromStream(it,null)}}catch(_:Exception){}; root.addView(drawerLayer,FrameLayout.LayoutParams(-1,-1)); if(widgets){fillWidgets(); addSavedWidgetsInDrawer()} else fillGrid("")
    }
    private fun fillGrid(query:String){
        if(!::appGrid.isInitialized)return; appGrid.removeAllViews(); if(widgetMode)return
        val mode=prefs.getString("sort","A-Z")?:"A-Z"
        val q=query.trim().lowercase()
        val sorted=when(mode){"Z-A"->apps.sortedByDescending{it.label.lowercase()};"Más usadas"->apps.sortedWith(compareByDescending<AppInfo>{it.last}.thenBy{it.label.lowercase()});"Más recientes"->apps.sortedByDescending{prefs.getLong("installed_${it.pkg}",it.last)};else->apps.sortedBy{it.label.lowercase()}}
        sorted.filter{q.isEmpty()||it.label.lowercase().contains(q)}.forEach{appGrid.addView(appCell(it))}
    }
    private fun appCell(a:AppInfo):View{
        val size=(resources.displayMetrics.widthPixels / prefs.getInt("drawer_cols",4)).coerceAtLeast(72)
        val cell=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;setPadding(4,12,4,12);setOnClickListener{animateLaunch(a)};setOnLongClickListener{showAppOptions(a);true}}
        cell.addView(ImageView(this).apply{setImageDrawable(a.icon)},LinearLayout.LayoutParams(48,48));cell.addView(text(a.label,11f).apply{gravity=Gravity.CENTER;maxLines=1;ellipsize=android.text.TextUtils.TruncateAt.END})
        return cell.apply{layoutParams=android.widget.GridLayout.LayoutParams().apply{width=size;height=92}}
    }
    private fun animateLaunch(a:AppInfo){ val icon=ImageView(this).apply{setImageDrawable(a.icon);scaleX=.2f;scaleY=.2f;alpha=.4f};root.addView(icon,FrameLayout.LayoutParams(110,110,Gravity.CENTER));icon.animate().scaleX(5f).scaleY(5f).alpha(0f).setDuration(240).withEndAction{root.removeView(icon);launch(a)}.start() }
    private fun addSavedWidgetsInDrawer(){ val sc=drawerLayer.getChildAt(2) as? ScrollView ?: return; val l=FrameLayout(this); sc.removeAllViews();sc.addView(l);addSavedWidgets(l,"drawer") }
    private fun fillWidgets(){
        appGrid.removeAllViews(); val providers=manager.installedProviders.sortedWith(compareBy({it.loadLabel(packageManager).toString().lowercase()},{it.provider.className}))
        providers.forEach{p-> val item=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;setPadding(12,12,12,12);setBackground(bg(0xFF292B3E.toInt(),18f));setOnClickListener{showWidgetDetail(p,"drawer")}}
            val label=p.loadLabel(packageManager).toString(); val app=try{packageManager.getApplicationLabel(packageManager.getApplicationInfo(p.provider.packageName,0)).toString()}catch(_:Exception){p.provider.packageName}
            item.addView(text("$app\n$label · ${p.minWidth}×${p.minHeight} dp",14f),LinearLayout.LayoutParams(0,64,1f));item.addView(button("Añadir"){showWidgetDetail(p,"drawer")});appGrid.addView(item,android.widget.GridLayout.LayoutParams().apply{width=resources.displayMetrics.widthPixels-40;height=90})
        }
    }
    private fun showWidgetDetail(p:AppWidgetProviderInfo, dest:String){
        val app=try{packageManager.getApplicationLabel(packageManager.getApplicationInfo(p.provider.packageName,0)).toString()}catch(_:Exception){p.provider.packageName};val label=p.loadLabel(packageManager).toString()
        android.app.AlertDialog.Builder(this).setTitle(app).setMessage("Widget: $label\nTamaño inicial: ${p.minWidth} × ${p.minHeight} dp\nProveedor: ${p.provider.className}").setNegativeButton("Cancelar",null).setPositiveButton("Continuar"){_,_->addWidget(p,dest)}.show()
    }
    private fun addWidget(p:AppWidgetProviderInfo,dest:String){
        val id=host.allocateAppWidgetId(); val bound=manager.bindAppWidgetIdIfAllowed(id,p.provider)
        if(!bound){try{startActivityForResult(Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id).putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER,p.provider),710)}catch(_:Exception){Toast.makeText(this,"Android no permitió añadir este widget",Toast.LENGTH_LONG).show()};return}
        attachWidget(id,p,dest)
    }
    override fun onActivityResult(req:Int,res:Int,data:Intent?){super.onActivityResult(req,res,data); if(req==710&&res==RESULT_OK){val id=data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,-1)?:-1;if(id!=-1){val p=manager.getAppWidgetInfo(id);if(p!=null)attachWidget(id,p,if(drawerOpen)"drawer" else "home")}};if(req==711&&res==RESULT_OK){data?.data?.let{addFileShortcut(it)}};if(req==713&&res==RESULT_OK){data?.data?.let{u->try{contentResolver.takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION)}catch(_:Exception){};prefs.edit().putString("wall_home",u.toString()).apply();applyWallpaper()}}}
    private fun attachWidget(id:Int,p:AppWidgetProviderInfo,dest:String){
        val v=host.createView(this,id,p);v.setAppWidget(id,p);v.setOnLongClickListener{showWidgetOptions(v,id,dest);true};v.setOnTouchListener(WidgetTouch(v,id,dest))
        val layer:FrameLayout=if(dest=="drawer"&&drawerOpen){ val sc=drawerLayer.getChildAt(2) as? ScrollView; var l=sc?.getChildAt(0) as? FrameLayout; if(l==null){val nf=FrameLayout(this);sc?.removeAllViews();sc?.addView(nf);l=nf}; l ?: homeLayer }else homeLayer
        val d=resources.displayMetrics.density; val w=max(140,(p.minWidth*d).toInt());val h=max(100,(p.minHeight*d).toInt())
        val x=prefs.getInt("x_${dest}_$id",24);val y=prefs.getInt("y_${dest}_$id",if(dest=="home")120 else 220)
        layer.addView(v,FrameLayout.LayoutParams(w,h).apply{leftMargin=x;topMargin=y});prefs.edit().putString("widget_dest_$id",dest).apply()
        if(drawerOpen&&dest=="drawer") Toast.makeText(this,"Widget añadido al cajón",Toast.LENGTH_SHORT).show()
    }
    private inner class WidgetTouch(val v:View,val id:Int,val dest:String):View.OnTouchListener{
        var sx=0f;var sy=0f;var ox=0;var oy=0;var dx=0f;var dy=0f;var oldDist=0f;var oldAngle=0f;var multi=false
        override fun onTouch(view:View,e:MotionEvent):Boolean{val lp=v.layoutParams as? FrameLayout.LayoutParams?:return false
            when(e.actionMasked){MotionEvent.ACTION_DOWN->{sx=e.rawX;sy=e.rawY;ox=lp.leftMargin;oy=lp.topMargin;multi=false;return false}
                MotionEvent.ACTION_POINTER_DOWN->{if(e.pointerCount>=2){multi=true;dx=e.getX(1)-e.getX(0);dy=e.getY(1)-e.getY(0);oldDist=kotlin.math.sqrt(dx*dx+dy*dy);oldAngle=Math.toDegrees(kotlin.math.atan2(dy.toDouble(),dx.toDouble())).toFloat();return true}}
                MotionEvent.ACTION_MOVE->{if(multi&&e.pointerCount>=2){dx=e.getX(1)-e.getX(0);dy=e.getY(1)-e.getY(0);val dist=kotlin.math.sqrt(dx*dx+dy*dy);if(oldDist>0){val scale=(dist/oldDist).coerceIn(.8f,1.2f);lp.width=(lp.width*scale).toInt().coerceIn(80,resources.displayMetrics.widthPixels);lp.height=(lp.height*scale).toInt().coerceIn(80,resources.displayMetrics.heightPixels);val angle=Math.toDegrees(kotlin.math.atan2(dy.toDouble(),dx.toDouble())).toFloat();v.rotation+=angle-oldAngle;oldAngle=angle;oldDist=dist;v.layoutParams=lp;manager.updateAppWidgetOptions(id,Bundle().apply{putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,(lp.width/resources.displayMetrics.density).toInt());putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,(lp.height/resources.displayMetrics.density).toInt())})};return true};if(e.pointerCount==1){lp.leftMargin=ox+(e.rawX-sx).toInt();lp.topMargin=oy+(e.rawY-sy).toInt();v.layoutParams=lp;return true}}
                MotionEvent.ACTION_UP->{if(!multi && (kotlin.math.abs(e.rawX-sx)>12||kotlin.math.abs(e.rawY-sy)>12)){prefs.edit().putInt("x_${dest}_$id",lp.leftMargin).putInt("y_${dest}_$id",lp.topMargin).apply();return true}}
            };return multi
        }
    }
    private fun showWidgetOptions(v:View,id:Int,dest:String){android.app.AlertDialog.Builder(this).setTitle("Widget").setItems(arrayOf("Cambiar tamaño", "Quitar widget", "Editar widget")){_,which->when(which){0->Toast.makeText(this,"Usa dos dedos para cambiar el tamaño y girarlo",Toast.LENGTH_LONG).show();1->{(v.parent as? ViewGroup)?.removeView(v);host.deleteAppWidgetId(id);prefs.edit().remove("widget_dest_$id").apply()};2->try{host.startAppWidgetConfigureActivityForResult(this,id,0,712,null)}catch(_:Exception){Toast.makeText(this,"Este widget no ofrece configuración",Toast.LENGTH_SHORT).show()}}}.show()}
    private fun showHomeMenu(){android.app.AlertDialog.Builder(this).setTitle("Pantalla de inicio").setItems(arrayOf("Widgets","Fondo de pantalla","Ajustes de la pantalla","Añadir archivo o imagen","Cajón de aplicaciones")){_,w->when(w){0->showDrawer(true);1->chooseWallpaper();2->startActivity(Intent(this,SettingsActivity::class.java));3->pickFile();4->showDrawer(false)}}.show()}
    private fun showAppOptions(a:AppInfo){android.app.AlertDialog.Builder(this).setTitle(a.label).setItems(arrayOf("Abrir","Elegir como acceso rápido","Información de la aplicación")){_,w->when(w){0->launch(a);1->chooseFavorite(a);2->startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:${a.pkg}")))}}.show()}
    private fun chooseFavorite(a:AppInfo){android.app.AlertDialog.Builder(this).setTitle("Asignar acceso rápido").setItems(arrayOf("Acceso 1","Acceso 2","Acceso 3")){_,i->prefs.edit().putString("fav$i",a.pkg).apply();Toast.makeText(this,"${a.label} asignada al acceso ${i+1}",Toast.LENGTH_SHORT).show();build()}.show()}
    private fun showHome(){drawerOpen=false;root.removeView(drawerLayer)}
    private fun pickFile(){try{startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),711)}catch(_:Exception){}}
    private fun addFileShortcut(uri:Uri){val name=contentResolver.query(uri,null,null,null,null)?.use{if(it.moveToFirst()){val i=it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);if(i>=0)it.getString(i)else "Archivo"}else "Archivo"}?:"Archivo";val b=TextView(this).apply{text="📄\n$name";gravity=Gravity.CENTER;setTextColor(Color.WHITE);setBackground(bg(0x55333355));setOnClickListener{try{startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,contentResolver.getType(uri)?:"*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))}catch(_:Exception){}};setOnLongClickListener{homeLayer.removeView(this);true}};homeLayer.addView(b,FrameLayout.LayoutParams(120,100,Gravity.TOP or Gravity.LEFT).apply{leftMargin=40;topMargin=200})}
    private fun chooseWallpaper(){val i=Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");startActivityForResult(i,713)}
    private fun cycleWallpaper(){ }
    private fun applyWallpaper(){val u=prefs.getString("wall_home",null);if(u!=null)try{val d=contentResolver.openInputStream(Uri.parse(u))?.use{android.graphics.drawable.Drawable.createFromStream(it,null)};if(d!=null)homeLayer.background=d}catch(_:Exception){}}
}

private class SimpleWatcher(val changed:(String)->Unit):android.text.TextWatcher{
 override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
 override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){changed(s?.toString()?:"")}
 override fun afterTextChanged(s:android.text.Editable?){}
}
