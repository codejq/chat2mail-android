package com.quantumbilling.chat2mail;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;

import java.util.ArrayList;
import java.util.List;

public class RulesActivity extends AppCompatActivity {
    private static final String[] CHAT = {Db.CHAT_ANY, Db.CHAT_PERSONAL, Db.CHAT_GROUP};
    private static final int[] CHAT_LABEL = {R.string.chat_any, R.string.chat_personal, R.string.chat_group};
    private Db db;
    private RecyclerView list;

    @Override protected void onCreate(Bundle b) {
        EdgeToEdge.enable(this);
        super.onCreate(b);
        setContentView(R.layout.activity_list);
        Ui.toolbar(this, R.string.rules);
        db = Db.get(this);
        Prefs prefs = new Prefs(this);
        ((TextView) findViewById(R.id.intro)).setText(R.string.rules_intro);
        MaterialSwitch all = findViewById(R.id.forwardAll);
        all.setVisibility(View.VISIBLE);
        all.setChecked(prefs.forwardAll());
        all.setOnCheckedChangeListener((v, on) -> prefs.setForwardAll(on));
        // Which apps to read
        LinearLayout parent = (LinearLayout) all.getParent();
        int at = parent.indexOfChild(all);
        MaterialSwitch wa = sw(R.string.app_whatsapp, prefs.appWhatsApp()), wab = sw(R.string.app_business, prefs.appBusiness());
        wa.setOnCheckedChangeListener((v, on) -> prefs.setAppWhatsApp(on));
        wab.setOnCheckedChangeListener((v, on) -> prefs.setAppBusiness(on));
        parent.addView(wa, at); parent.addView(wab, at + 1);
        MaterialButton add = findViewById(R.id.action);
        add.setText(R.string.add_rule);
        add.setOnClickListener(v -> edit(new Db.Rule()));
        list = findViewById(R.id.list);
        list.setLayoutManager(new LinearLayoutManager(this));
        load();
    }

    private MaterialSwitch sw(int text, boolean on) {
        MaterialSwitch s = new MaterialSwitch(this);
        s.setText(text); s.setChecked(on);
        int p = (int) (16 * getResources().getDisplayMetrics().density);
        s.setPadding(p, 0, p, 0);
        return s;
    }

    private String describe(Db.Rule r) {
        List<String> parts = new ArrayList<>();
        if (!Db.CHAT_ANY.equals(r.chat)) parts.add(getString(Db.CHAT_GROUP.equals(r.chat) ? R.string.chat_group : R.string.chat_personal));
        if (!TextUtils.isEmpty(r.sender)) parts.add(getString(R.string.d_from, r.sender));
        if (!TextUtils.isEmpty(r.grp)) parts.add(getString(R.string.d_group, r.grp));
        if (!TextUtils.isEmpty(r.text)) parts.add(getString(R.string.d_text, r.text));
        if (r.link) parts.add(getString(R.string.d_link));
        return parts.isEmpty() ? getString(R.string.d_all) : TextUtils.join(" · ", parts);
    }

    private void load() {
        List<Db.Rule> rules = db.rules();
        TextView empty = findViewById(R.id.empty);
        empty.setText(R.string.no_rules);
        empty.setVisibility(rules.isEmpty() ? View.VISIBLE : View.GONE);
        list.setAdapter(new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @NonNull @Override public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup p, int t) {
                return new RecyclerView.ViewHolder(LayoutInflater.from(p.getContext()).inflate(R.layout.item_row, p, false)) { };
            }
            @Override public void onBindViewHolder(@NonNull RecyclerView.ViewHolder h, int i) {
                Db.Rule r = rules.get(i);
                View v = h.itemView;
                ((TextView) v.findViewById(R.id.title)).setText(TextUtils.isEmpty(r.name) ? r.email : r.name);
                TextView badge = v.findViewById(R.id.badge);
                badge.setText(""); badge.setVisibility(View.GONE);
                ((TextView) v.findViewById(R.id.line1)).setText("→ " + r.email);
                ((TextView) v.findViewById(R.id.line2)).setText(describe(r));
                v.setOnClickListener(x -> edit(r));
            }
            @Override public int getItemCount() { return rules.size(); }
        });
    }

    private void edit(Db.Rule r) {
        View form = LayoutInflater.from(this).inflate(R.layout.dialog_rule, null);
        TextInputEditText name = form.findViewById(R.id.name), sender = form.findViewById(R.id.sender),
                grp = form.findViewById(R.id.grp), text = form.findViewById(R.id.text), email = form.findViewById(R.id.email);
        MaterialCheckBox link = form.findViewById(R.id.link);
        ChipGroup chat = form.findViewById(R.id.chat);
        for (int i = 0; i < CHAT.length; i++) {
            Chip c = (Chip) getLayoutInflater().inflate(R.layout.chip_choice, chat, false);
            c.setId(View.generateViewId()); c.setText(CHAT_LABEL[i]); c.setTag(CHAT[i]); c.setChecked(CHAT[i].equals(r.chat));
            chat.addView(c);
        }
        name.setText(r.name); sender.setText(r.sender); grp.setText(r.grp); text.setText(r.text); email.setText(r.email); link.setChecked(r.link);
        MaterialAlertDialogBuilder d = new MaterialAlertDialogBuilder(this)
                .setTitle(r.id == 0 ? R.string.add_rule : R.string.edit_rule).setView(form)
                .setPositiveButton(R.string.save, null).setNegativeButton(R.string.cancel, null);
        if (r.id != 0) d.setNeutralButton(R.string.delete, (x, w) -> { db.deleteRule(r.id); load(); });
        AlertDialog dlg = d.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String e = str(email);
            if (!e.contains("@")) { email.setError(getString(R.string.fill_required)); return; }
            r.name = str(name); r.sender = str(sender); r.grp = str(grp); r.text = str(text); r.email = e; r.link = link.isChecked();
            for (int i = 0; i < chat.getChildCount(); i++) { Chip c = (Chip) chat.getChildAt(i); if (c.isChecked()) r.chat = (String) c.getTag(); }
            db.saveRule(r); load(); dlg.dismiss();
        });
    }

    private static String str(TextInputEditText t) { return t.getText() == null ? "" : t.getText().toString().trim(); }
}
