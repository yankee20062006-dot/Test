package it.gm.prezzo

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.*
import android.text.InputType
import android.widget.*
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var list: LinearLayout

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        schedule(this)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 40, 40, 40) }
        val target = EditText(this).apply {
            hint = "Avvisami sotto € (facoltativo)"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText(prefs(context).getString("target", ""))
        }
        val button = Button(this).apply { text = "Controlla ora" }
        button.setOnClickListener {
            prefs(this).edit().putString("target", target.text.toString().replace(',', '.')).apply()
            button.isEnabled = false
            thread {
                checkAll(applicationContext)
                runOnUiThread { button.isEnabled = true; show() }
            }
        }
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(target); root.addView(button); root.addView(list)
        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() { super.onResume(); show() }

    private fun show() {
        list.removeAllViews()
        val p = prefs(this)
        STORES.forEachIndexed { i, s ->
            val price = if (p.contains("last$i")) "${s.cur}%.2f".format(p.getFloat("last$i", 0f)) else "—"
            list.addView(TextView(this).apply {
                textSize = 17f
                setPadding(0, 36, 0, 0)
                text = "${s.name}: $price\n${p.getString("err$i", "Mai controllato")}\n${p.getString("hist$i", "")}"
                setOnClickListener { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(s.url))) }
            })
        }
    }
}
