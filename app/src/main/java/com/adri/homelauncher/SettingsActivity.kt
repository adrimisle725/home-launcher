package com.adri.homelauncher

import android.app.Activity
import android.app.WallpaperManager
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.*

class SettingsActivity : Activity() {
    private val p by lazy { getSharedPreferences("home", MODE_PRIVATE) }
    private var pending = "home"
    private fun t(s:String,size:Float=16f)=TextView(this).apply{text=s;textSize=size;setTextColor(Color.WHITE);setPadding(0,12,0,8)}
    private fun b(s:String,f:()->Unit)=Button(this).apply{text=s;setOnClickListener{f()}}
    override fun onCreate(saved:Bundle?){super.onCreate(saved); build()}
    private fun build(){
        val l=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(24,32,24,24);setBackgroundColor(0xFF151622.toInt())}
        l.addView(t("Ajustes de Home Launcher",24f))
        l.addView(t("Orden del cajón de aplicaciones"))
        val sort=Spinner(this);val sorts=listOf("A-Z","Z-A","Más usadas","Más recientes");sort.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,sorts);sort.setSelection(sorts.indexOf(p.getString("sort","A-Z")).coerceAtLeast(0));l.addView(sort);sort.onItemSelectedListener=object:android.widget.AdapterView.OnItemSelectedListener{override fun onItemSelected(a:android.widget.AdapterView<*>?,v:android.view.View?,i:Int,id:Long){p.edit().putString("sort",sorts[i]).apply()};override fun onNothingSelected(a:android.widget.AdapterView<*>?) {}}
        l.addView(t("Columnas de iconos en el cajón"));val cols=Spinner(this);val values=(3..7).map{it.toString()};cols.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,values);cols.setSelection((p.getInt("drawer_cols",4)-3).coerceIn(0,4));cols.onItemSelectedListener=object:android.widget.AdapterView.OnItemSelectedListener{override fun onItemSelected(a:android.widget.AdapterView<*>?,v:android.view.View?,i:Int,id:Long){p.edit().putInt("drawer_cols",values[i].toInt()).apply()};override fun onNothingSelected(a:android.widget.AdapterView<*>?) {}};l.addView(cols)
        l.addView(t("Añadir automáticamente las aplicaciones nuevas a Inicio"))
        val auto=Switch(this).apply{text="Añadir cuando instalo una app";setTextColor(Color.WHITE);isChecked=p.getBoolean("auto_add_new",false);setOnCheckedChangeListener{_,v->p.edit().putBoolean("auto_add_new",v).apply()}}
        l.addView(auto)
        l.addView(t("Tres accesos rápidos"))
        for(i in 0..2){l.addView(b("Elegir aplicación para acceso ${i+1}"){chooseApp(i)})}
        l.addView(t("Fondos de pantalla"))
        l.addView(b("Cambiar fondo de inicio"){chooseImage("home")})
        l.addView(b("Cambiar fondo del cajón"){chooseImage("drawer")})
        l.addView(b("Aplicar imagen a pantalla de bloqueo"){chooseImage("lock")})
        l.addView(b("Elegir fondo animado (configuración de Android)"){startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))})
        l.addView(t("Seleccionar Home Launcher como aplicación de inicio"))
        l.addView(b("Establecer Home Launcher como predeterminado"){try{startActivity(Intent(Settings.ACTION_HOME_SETTINGS))}catch(_:Exception){try{startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))}catch(_:Exception){Toast.makeText(this,"Abre Ajustes de Android y busca Aplicaciones predeterminadas → Aplicación de inicio",Toast.LENGTH_LONG).show()}}})
        l.addView(t("Los fondos separados de inicio/cajón se muestran dentro de Home Launcher. Android y algunos fabricantes pueden limitar el fondo de bloqueo o los fondos animados.",13f))
        setContentView(ScrollView(this).apply{addView(l)})
    }
    private fun chooseImage(target:String){pending=target;startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"),5)}
    private fun chooseApp(slot:Int){
        @Suppress("DEPRECATION") val list=packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0).sortedBy{it.loadLabel(packageManager).toString().lowercase()}
        val names=list.map{it.loadLabel(packageManager).toString()}.toTypedArray()
        android.app.AlertDialog.Builder(this).setTitle("Elige la aplicación").setItems(names){_,which->val pkg=list[which].activityInfo.packageName;p.edit().putString("fav$slot",pkg).apply();Toast.makeText(this,"Acceso ${slot+1} actualizado",Toast.LENGTH_SHORT).show()}.show()
    }
    override fun onActivityResult(req:Int,res:Int,data:Intent?){super.onActivityResult(req,res,data);if(req!=5||res!=RESULT_OK)return;val u=data?.data?:return;try{contentResolver.takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION)}catch(_:Exception){}
        when(pending){"home","drawer"->{p.edit().putString("wall_$pending",u.toString()).apply();Toast.makeText(this,"Fondo guardado para ${if(pending=="home")"inicio" else "cajón"}",Toast.LENGTH_LONG).show()};"lock"->{try{contentResolver.openInputStream(u)?.use{WallpaperManager.getInstance(this).setStream(it,null,true,WallpaperManager.FLAG_LOCK)};Toast.makeText(this,"Fondo de bloqueo aplicado",Toast.LENGTH_LONG).show()}catch(e:Exception){Toast.makeText(this,"Android no permitió cambiar el fondo de bloqueo",Toast.LENGTH_LONG).show()}}}
    }
}
