package br.com.infoand.browser;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.inputmethod.EditorInfo;
import android.content.SharedPreferences;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final String DEFAULT_API_BASE = "https://wequilibriobemestar.sytes.net/browser-api";

    private static final int NAVY = Color.rgb(20, 34, 53);
    private static final int NAVY_2 = Color.rgb(27, 48, 72);
    private static final int CYAN = Color.rgb(40, 197, 216);
    private static final int LIME = Color.rgb(182, 237, 103);
    private static final int BG = Color.rgb(243, 246, 250);
    private static final int MUTED = Color.rgb(102, 116, 132);
    private static final int WHITE = Color.WHITE;

    private static final int GROUP_NAVIGATION = 1;
    private static final int GROUP_SAVED = 2;
    private static final int GROUP_PRIVACY = 3;
    private static final int GROUP_CONNECTION = 4;

    private static final int MENU_HOME = 10;
    private static final int MENU_BACK = 11;
    private static final int MENU_RELOAD = 12;
    private static final int MENU_ADD_FAVORITE = 20;
    private static final int MENU_FAVORITES = 21;
    private static final int MENU_HISTORY = 22;
    private static final int MENU_LOCAL_HISTORY = 30;
    private static final int MENU_CLEAR_LOCAL = 31;
    private static final int MENU_TOKEN = 40;
    private static final int MENU_TEST = 41;
    private static final int MENU_ABOUT = 42;

    private final ExecutorService io = Executors.newSingleThreadExecutor();

    private SharedPreferences prefs;
    private String apiBase = DEFAULT_API_BASE;

    private EditText address;
    private TextView status;
    private TextView connectionDot;
    private FrameLayout contentFrame;
    private ScrollView homeView;
    private ImageView pageView;
    private Bitmap currentScreenshot;

    private float downX;
    private float downY;

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private GradientDrawable outline(int fill, int stroke, int radius) {
        GradientDrawable drawable = shape(fill, radius);
        drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("infoand-browser", MODE_PRIVATE);

        // A URL da API é interna ao aplicativo. A interface solicita somente o token.
        apiBase = DEFAULT_API_BASE;
        prefs.edit().putString("server", DEFAULT_API_BASE).apply();

        getWindow().setStatusBarColor(NAVY);
        getWindow().setNavigationBarColor(NAVY);
        buildInterface();
        showHome();
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(null, android.graphics.Typeface.BOLD);
        return view;
    }

    private Button actionButton(String label, int fill, int foreground, int textSize) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextColor(foreground);
        button.setTextSize(textSize);
        button.setTypeface(null, android.graphics.Typeface.BOLD);
        button.setPadding(dp(8), 0, dp(8), 0);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setBackground(shape(fill, 12));
        return button;
    }

    private LinearLayout vertical() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout horizontal() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    private LinearLayout.LayoutParams lp(int width, int height) {
        return new LinearLayout.LayoutParams(width < 0 ? width : dp(width), height < 0 ? height : dp(height));
    }

    private void buildInterface() {
        LinearLayout root = vertical();
        root.setBackgroundColor(BG);

        // Barra de marca e ações essenciais.
        LinearLayout header = horizontal();
        header.setPadding(dp(14), dp(7), dp(10), dp(7));
        header.setBackgroundColor(NAVY);

        LinearLayout brand = vertical();
        TextView brandTitle = text("InfoAND Browser", 19, WHITE, true);
        TextView brandCaption = text("Navegação com Lightpanda", 11, Color.rgb(198, 211, 224), false);
        brand.addView(brandTitle);
        brand.addView(brandCaption);
        header.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));

        Button back = actionButton("‹", NAVY, WHITE, 27);
        Button reload = actionButton("↻", NAVY, WHITE, 24);
        Button home = actionButton("⌂", NAVY, WHITE, 24);
        Button more = actionButton("⋮", NAVY, WHITE, 25);

        for (Button button : new Button[]{back, reload, home, more}) {
            LinearLayout.LayoutParams p = lp(42, 44);
            p.leftMargin = dp(2);
            header.addView(button, p);
        }
        back.setOnClickListener(v -> goBack());
        reload.setOnClickListener(v -> reloadPage());
        home.setOnClickListener(v -> showHome());
        more.setOnClickListener(v -> showMenu(more));
        root.addView(header, lp(-1, 58));

        // Campo de endereço e pesquisa.
        LinearLayout addressArea = vertical();
        addressArea.setPadding(dp(12), dp(10), dp(12), dp(9));
        addressArea.setBackgroundColor(WHITE);

        LinearLayout addressRow = horizontal();
        addressRow.setPadding(dp(4), dp(3), dp(4), dp(3));
        addressRow.setBackground(outline(BG, Color.rgb(225, 231, 238), 14));

        TextView searchIcon = text("⌕", 25, MUTED, false);
        searchIcon.setGravity(Gravity.CENTER);
        addressRow.addView(searchIcon, lp(38, 42));

        address = new EditText(this);
        address.setSingleLine(true);
        address.setTextSize(15);
        address.setTextColor(NAVY);
        address.setHintTextColor(Color.rgb(133, 145, 158));
        address.setHint("Pesquisar ou digitar endereço");
        address.setImeOptions(EditorInfo.IME_ACTION_GO);
        address.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        address.setPadding(0, 0, dp(5), 0);
        address.setBackgroundColor(Color.TRANSPARENT);
        addressRow.addView(address, new LinearLayout.LayoutParams(0, dp(42), 1));

        Button go = actionButton("Ir", CYAN, NAVY, 14);
        addressRow.addView(go, lp(52, 38));
        go.setOnClickListener(v -> navigate());

        address.setOnEditorActionListener((v, action, event) -> {
            if (action == EditorInfo.IME_ACTION_GO ||
                    (event != null && event.getKeyCode() == android.view.KeyEvent.KEYCODE_ENTER)) {
                navigate();
                return true;
            }
            return false;
        });
        addressArea.addView(addressRow);
        root.addView(addressArea, lp(-1, 68));

        // Área alternável entre página inicial e captura da página remota.
        contentFrame = new FrameLayout(this);
        contentFrame.setBackgroundColor(BG);

        homeView = buildHomeView();
        pageView = new ImageView(this);
        pageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        pageView.setBackgroundColor(WHITE);
        pageView.setVisibility(android.view.View.GONE);
        pageView.setOnTouchListener((view, event) -> handlePageTouch(event));

        contentFrame.addView(homeView, new FrameLayout.LayoutParams(-1, -1));
        contentFrame.addView(pageView, new FrameLayout.LayoutParams(-1, -1));
        root.addView(contentFrame, new LinearLayout.LayoutParams(-1, 0, 1));

        // Rodapé de estado, sem endereço técnico ou informação de infraestrutura.
        LinearLayout footer = horizontal();
        footer.setPadding(dp(13), dp(8), dp(13), dp(8));
        footer.setBackgroundColor(WHITE);
        connectionDot = text("●", 12, LIME, true);
        footer.addView(connectionDot, lp(17, -2));
        status = text("Página inicial · pronto para navegar", 11, MUTED, false);
        footer.addView(status, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(footer, lp(-1, 38));

        setContentView(root);
    }

    private ScrollView buildHomeView() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);

        LinearLayout page = vertical();
        page.setPadding(dp(14), dp(18), dp(14), dp(24));

        LinearLayout hero = vertical();
        hero.setPadding(dp(18), dp(20), dp(18), dp(19));
        hero.setBackground(shape(NAVY, 18));

        TextView eyebrow = text("INFOAND  •  BROWSER", 11, CYAN, true);
        TextView headline = text("A internet começa aqui.", 23, WHITE, true);
        TextView description = text(
                "Pesquise, acesse seus sites e continue de onde parou.",
                13, Color.rgb(213, 223, 233), false);
        description.setPadding(0, dp(7), 0, 0);
        hero.addView(eyebrow);
        hero.addView(headline, lp(-1, -2));
        hero.addView(description);
        page.addView(hero, lp(-1, -2));

        TextView section = text("Acesso rápido", 15, NAVY, true);
        LinearLayout.LayoutParams sectionParams = lp(-1, -2);
        sectionParams.topMargin = dp(22);
        sectionParams.bottomMargin = dp(10);
        page.addView(section, sectionParams);

        LinearLayout shortcuts = horizontal();
        shortcuts.setGravity(Gravity.TOP);
        shortcuts.addView(shortcutCard("Google", "Pesquisar na web", "https://www.google.com"), new LinearLayout.LayoutParams(0, dp(92), 1));
        LinearLayout spacer = new LinearLayout(this);
        shortcuts.addView(spacer, lp(10, 1));
        shortcuts.addView(shortcutCard("YouTube", "Vídeos e canais", "https://m.youtube.com"), new LinearLayout.LayoutParams(0, dp(92), 1));
        page.addView(shortcuts);

        TextView savedTitle = text("Sua navegação", 15, NAVY, true);
        LinearLayout.LayoutParams savedParams = lp(-1, -2);
        savedParams.topMargin = dp(21);
        savedParams.bottomMargin = dp(9);
        page.addView(savedTitle, savedParams);

        LinearLayout continueCard = horizontal();
        continueCard.setPadding(dp(14), dp(12), dp(12), dp(12));
        continueCard.setBackground(outline(WHITE, Color.rgb(229, 235, 241), 14));
        LinearLayout continueText = vertical();
        continueText.addView(text("Continuar navegação", 14, NAVY, true));
        continueText.addView(text("Abrir o último endereço visitado", 11, MUTED, false));
        continueCard.addView(continueText, new LinearLayout.LayoutParams(0, -2, 1));
        Button continueButton = actionButton("Abrir", LIME, NAVY, 13);
        continueCard.addView(continueButton, lp(70, 38));
        continueButton.setOnClickListener(v -> continueLastPage());
        page.addView(continueCard);

        LinearLayout quickActions = horizontal();
        quickActions.setPadding(0, dp(12), 0, 0);
        TextView favorites = text("★  Favoritos", 13, NAVY_2, true);
        TextView history = text("◷  Histórico", 13, NAVY_2, true);
        favorites.setGravity(Gravity.CENTER);
        history.setGravity(Gravity.CENTER);
        favorites.setBackground(outline(WHITE, Color.rgb(229, 235, 241), 12));
        history.setBackground(outline(WHITE, Color.rgb(229, 235, 241), 12));
        quickActions.addView(favorites, new LinearLayout.LayoutParams(0, dp(42), 1));
        LinearLayout gap = new LinearLayout(this);
        quickActions.addView(gap, lp(9, 1));
        quickActions.addView(history, new LinearLayout.LayoutParams(0, dp(42), 1));
        favorites.setOnClickListener(v -> showSavedList("Favoritos", "favorites"));
        history.setOnClickListener(v -> showSavedList("Histórico", "history"));
        page.addView(quickActions);

        TextView note = text(
                "O navegador usa um motor remoto. O token de acesso é solicitado em Menu ⋮  >  Conexão e acesso.",
                11, MUTED, false);
        note.setPadding(dp(2), dp(17), dp(2), 0);
        page.addView(note);

        scroll.addView(page);
        return scroll;
    }

    private LinearLayout shortcutCard(String title, String subtitle, String url) {
        LinearLayout card = vertical();
        card.setPadding(dp(13), dp(13), dp(10), dp(10));
        card.setBackground(outline(WHITE, Color.rgb(229, 235, 241), 14));
        card.addView(text(title, 14, NAVY, true));
        TextView detail = text(subtitle, 11, MUTED, false);
        detail.setPadding(0, dp(5), 0, 0);
        card.addView(detail);
        card.setOnClickListener(v -> openUrl(url));
        return card;
    }

    private void showMenu(android.view.View anchor) {
        PopupMenu popup = new PopupMenu(this, anchor);
        Menu menu = popup.getMenu();

        menu.add(GROUP_NAVIGATION, MENU_HOME, 0, "Página inicial");
        menu.add(GROUP_NAVIGATION, MENU_BACK, 1, "Voltar");
        menu.add(GROUP_NAVIGATION, MENU_RELOAD, 2, "Recarregar página");

        menu.add(GROUP_SAVED, MENU_ADD_FAVORITE, 3, "Salvar página nos favoritos");
        menu.add(GROUP_SAVED, MENU_FAVORITES, 4, "Abrir favoritos");
        menu.add(GROUP_SAVED, MENU_HISTORY, 5, "Ver histórico");

        boolean historyPaused = prefs.getBoolean("pause_local_history", false);
        menu.add(GROUP_PRIVACY, MENU_LOCAL_HISTORY, 6,
                historyPaused ? "Registrar histórico local: desativado" : "Registrar histórico local: ativado");
        menu.add(GROUP_PRIVACY, MENU_CLEAR_LOCAL, 7, "Apagar histórico e favoritos locais");

        menu.add(GROUP_CONNECTION, MENU_TOKEN, 8, "Configurar token de acesso");
        menu.add(GROUP_CONNECTION, MENU_TEST, 9, "Testar conexão");
        menu.add(GROUP_CONNECTION, MENU_ABOUT, 10, "Sobre o InfoAND Browser");

        popup.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case MENU_HOME:
                    showHome();
                    return true;
                case MENU_BACK:
                    goBack();
                    return true;
                case MENU_RELOAD:
                    reloadPage();
                    return true;
                case MENU_ADD_FAVORITE:
                    addFavorite();
                    return true;
                case MENU_FAVORITES:
                    showSavedList("Favoritos", "favorites");
                    return true;
                case MENU_HISTORY:
                    showSavedList("Histórico", "history");
                    return true;
                case MENU_LOCAL_HISTORY:
                    toggleLocalHistory();
                    return true;
                case MENU_CLEAR_LOCAL:
                    clearLocalData();
                    return true;
                case MENU_TOKEN:
                    showTokenDialog();
                    return true;
                case MENU_TEST:
                    testConnection();
                    return true;
                case MENU_ABOUT:
                    showAbout();
                    return true;
                default:
                    return false;
            }
        });
        popup.show();
    }

    private void showHome() {
        if (homeView != null) homeView.setVisibility(android.view.View.VISIBLE);
        if (pageView != null) pageView.setVisibility(android.view.View.GONE);
        if (address != null) address.setText("");
        setStatus("Página inicial · pronto para navegar", false);
    }

    private void continueLastPage() {
        String last = prefs.getString("last_url", "").trim();
        if (last.isEmpty()) {
            setStatus("Ainda não há uma página anterior salva.", false);
            return;
        }
        openUrl(last);
    }

    private void openUrl(String url) {
        if (address != null) address.setText(url);
        navigate();
    }

    private void goBack() {
        if (!ready()) return;
        post("/api/browser/back", new JSONObject(), "Voltando para a página anterior…");
    }

    private void reloadPage() {
        if (!ready()) return;
        post("/api/browser/reload", new JSONObject(), "Recarregando página…");
    }

    private void addFavorite() {
        String url = address == null ? "" : address.getText().toString().trim();
        if (url.isEmpty()) {
            setStatus("Abra uma página antes de salvá-la nos favoritos.", false);
            return;
        }
        JSONArray items = getArray("favorites");
        for (int i = 0; i < items.length(); i++) {
            if (url.equals(items.optString(i))) {
                setStatus("Esta página já está nos favoritos.", false);
                return;
            }
        }
        items.put(url);
        prefs.edit().putString("favorites", items.toString()).apply();
        setStatus("Página adicionada aos favoritos.", true);
    }

    private void showSavedList(String title, String key) {
        JSONArray items = getArray(key);
        if (items.length() == 0) {
            setStatus(title + " ainda está vazio.", false);
            return;
        }

        String[] values = new String[items.length()];
        for (int i = 0; i < items.length(); i++) values[i] = items.optString(i);

        ListView list = new ListView(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(
                this, android.R.layout.simple_list_item_1, values);
        list.setAdapter(adapter);

        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(this)
                .setTitle(title)
                .setView(list)
                .setNegativeButton("Fechar", null)
                .create();

        list.setOnItemClickListener((parent, view, position, id) -> {
            String selected = values[position];
            dialog.dismiss();
            openUrl(selected);
        });

        list.setOnItemLongClickListener((parent, view, position, id) -> {
            String selected = values[position];
            new android.app.AlertDialog.Builder(this)
                    .setTitle("Remover item?")
                    .setMessage("Remover este endereço de " + title.toLowerCase() + "?")
                    .setNegativeButton("Cancelar", null)
                    .setPositiveButton("Remover", (d, which) -> {
                        JSONArray updated = new JSONArray();
                        for (int i = 0; i < items.length(); i++) {
                            if (i != position) updated.put(items.optString(i));
                        }
                        prefs.edit().putString(key, updated.toString()).apply();
                        dialog.dismiss();
                        setStatus("Item removido.", false);
                    }).show();
            return true;
        });
        dialog.show();
    }

    private JSONArray getArray(String key) {
        try {
            return new JSONArray(prefs.getString(key, "[]"));
        } catch (Exception ignored) {
            return new JSONArray();
        }
    }

    private void saveHistory(String url) {
        // Este controle afeta apenas o histórico salvo no aparelho.
        if (prefs.getBoolean("pause_local_history", false)) return;

        JSONArray old = getArray("history");
        JSONArray updated = new JSONArray();
        updated.put(url);

        for (int i = 0; i < old.length() && i < 99; i++) {
            String item = old.optString(i);
            if (!url.equals(item)) updated.put(item);
        }
        prefs.edit().putString("history", updated.toString()).apply();
    }

    private void toggleLocalHistory() {
        boolean paused = !prefs.getBoolean("pause_local_history", false);
        prefs.edit().putBoolean("pause_local_history", paused).apply();

        if (paused) {
            setStatus("Histórico local pausado. Isso não ativa modo anônimo no site.", false);
        } else {
            setStatus("Registro do histórico local ativado.", false);
        }
    }

    private void clearLocalData() {
        new android.app.AlertDialog.Builder(this)
                .setTitle("Apagar dados locais")
                .setMessage("Serão apagados os favoritos e o histórico salvos neste aparelho. Isso não apaga cookies, sessões ou dados mantidos pelo motor remoto.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Apagar", (dialog, which) -> {
                    prefs.edit()
                            .remove("history")
                            .remove("favorites")
                            .remove("last_url")
                            .apply();
                    if (address != null) address.setText("");
                    setStatus("Histórico e favoritos locais apagados.", false);
                    showHome();
                })
                .show();
    }

    private void showTokenDialog() {
        EditText token = new EditText(this);
        token.setSingleLine(true);
        token.setHint("Token de acesso");
        token.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        token.setText(prefs.getString("session_token", ""));
        token.setSelection(token.getText().length());

        LinearLayout fields = vertical();
        fields.setPadding(dp(8), dp(5), dp(8), dp(2));
        fields.addView(token, lp(-1, 48));

        new android.app.AlertDialog.Builder(this)
                .setTitle("Conexão e acesso")
                .setMessage("Informe somente o token de acesso fornecido. O endereço do serviço já está configurado no aplicativo.")
                .setView(fields)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Salvar", (dialog, which) -> {
                    String value = token.getText().toString().trim();
                    prefs.edit()
                            .putString("server", DEFAULT_API_BASE)
                            .putString("session_token", value)
                            .apply();
                    apiBase = DEFAULT_API_BASE;
                    setStatus(value.isEmpty()
                            ? "Token não configurado."
                            : "Token salvo neste aparelho.", !value.isEmpty());
                })
                .show();
    }

    private void showAbout() {
        new android.app.AlertDialog.Builder(this)
                .setTitle("InfoAND Browser")
                .setMessage("Navegador InfoAND para Android 7.1 ou superior. A interface Android envia os comandos ao motor remoto Lightpanda e exibe a captura da página. O aplicativo não usa Chromium, WebView ou Gecko como motor de navegação.")
                .setPositiveButton("OK", null)
                .show();
    }

    private boolean ready() {
        if (apiBase == null || apiBase.isEmpty()) apiBase = DEFAULT_API_BASE;
        if (prefs.getString("session_token", "").trim().isEmpty()) {
            setStatus("Configure o token de acesso em Menu ⋮  >  Conexão e acesso.", false);
            showTokenDialog();
            return false;
        }
        return true;
    }

    private void navigate() {
        if (!ready()) return;
        String value = address.getText().toString().trim();
        if (value.isEmpty()) return;

        String url = normalizeAddress(value);
        if (url == null || url.isEmpty()) {
            setStatus("Digite um endereço ou termo de pesquisa válido.", false);
            return;
        }

        address.setText(url);
        saveHistory(url);
        prefs.edit().putString("last_url", url).apply();

        JSONObject payload = new JSONObject();
        try {
            payload.put("url", url);
        } catch (Exception ignored) {
            setStatus("Não foi possível preparar a navegação.", false);
            return;
        }

        hideKeyboard();
        post("/api/browser/navigate", payload, "Solicitando página…");
    }

    private String normalizeAddress(String value) {
        try {
            if (value.contains("://")) return value;
            if (value.contains(" ") || !value.contains(".")) {
                return "https://www.google.com/search?q=" + URLEncoder.encode(value, "UTF-8");
            }
            return "https://" + value;
        } catch (Exception ignored) {
            return null;
        }
    }

    private void hideKeyboard() {
        try {
            ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
                    .hideSoftInputFromWindow(address.getWindowToken(), 0);
            address.clearFocus();
        } catch (Exception ignored) {
        }
    }

    private void post(String path, JSONObject body, String progressMessage) {
        if (!ready()) return;
        setStatus(progressMessage, true);

        io.execute(() -> {
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL(apiBase + path).openConnection();
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(12000);
                connection.setReadTimeout(30000);
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                connection.setRequestProperty("Accept", "application/json");
                connection.setRequestProperty("Authorization",
                        "Bearer " + prefs.getString("session_token", ""));

                try (OutputStream output = connection.getOutputStream()) {
                    output.write(body.toString().getBytes(StandardCharsets.UTF_8));
                    output.flush();
                }

                int code = connection.getResponseCode();
                String response = read(code < 400
                        ? connection.getInputStream()
                        : connection.getErrorStream());

                if (code < 200 || code >= 300) {
                    String detail = safeError(response);
                    String message = code == 401
                            ? "Token recusado. Confira o token de acesso."
                            : "Não foi possível concluir o comando (HTTP " + code + ").";
                    if (!detail.isEmpty() && code != 401) message += " " + detail;
                    final String result = message;
                    runOnUiThread(() -> setStatus(result, false));
                    return;
                }

                runOnUiThread(() -> setStatus("Comando enviado · atualizando página…", true));
                loadScreenshot();
            } catch (Exception exception) {
                runOnUiThread(() -> setStatus(
                        "Falha de comunicação. Verifique a conexão e tente novamente.", false));
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
    }

    private String safeError(String response) {
        if (response == null || response.trim().isEmpty()) return "";
        try {
            JSONObject object = new JSONObject(response);
            String message = object.optString("error", object.optString("message", ""));
            if (message.length() > 90) message = message.substring(0, 90);
            return message;
        } catch (Exception ignored) {
            return "";
        }
    }

    private boolean handlePageTouch(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            downX = event.getX();
            downY = event.getY();
            return true;
        }

        if (event.getAction() == MotionEvent.ACTION_UP) {
            float dx = event.getX() - downX;
            float dy = event.getY() - downY;
            float scale = imageScale();
            if (scale <= 0) return true;

            if (Math.abs(dx) > dp(35) || Math.abs(dy) > dp(35)) {
                JSONObject payload = pair("deltaX", Math.round(-dx / scale),
                        "deltaY", Math.round(-dy / scale));
                post("/api/browser/scroll", payload, "Rolando página…");
            } else {
                int[] point = pagePoint(event.getX(), event.getY());
                if (point != null) {
                    post("/api/browser/click", pair("x", point[0], "y", point[1]),
                            "Abrindo item…");
                }
            }
            return true;
        }
        return true;
    }

    private JSONObject pair(String firstKey, Object first, String secondKey, Object second) {
        JSONObject object = new JSONObject();
        try {
            object.put(firstKey, first);
            object.put(secondKey, second);
        } catch (Exception ignored) {
        }
        return object;
    }

    private float imageScale() {
        if (currentScreenshot == null || pageView.getWidth() == 0 || pageView.getHeight() == 0) {
            return 0;
        }
        return Math.min(
                (float) pageView.getWidth() / currentScreenshot.getWidth(),
                (float) pageView.getHeight() / currentScreenshot.getHeight());
    }

    private int[] pagePoint(float x, float y) {
        float scale = imageScale();
        if (scale <= 0) return null;

        float left = (pageView.getWidth() - currentScreenshot.getWidth() * scale) / 2f;
        float top = (pageView.getHeight() - currentScreenshot.getHeight() * scale) / 2f;
        float pageX = (x - left) / scale;
        float pageY = (y - top) / scale;

        if (pageX < 0 || pageY < 0
                || pageX >= currentScreenshot.getWidth()
                || pageY >= currentScreenshot.getHeight()) return null;

        return new int[]{Math.round(pageX), Math.round(pageY)};
    }

    private void loadScreenshot() {
        if (!ready()) return;

        io.execute(() -> {
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL(apiBase + "/api/browser/screenshot")
                        .openConnection();
                connection.setConnectTimeout(12000);
                connection.setReadTimeout(30000);
                connection.setRequestProperty("Accept", "application/json");
                connection.setRequestProperty("Authorization",
                        "Bearer " + prefs.getString("session_token", ""));

                int code = connection.getResponseCode();
                if (code < 200 || code >= 300) throw new IOException("HTTP " + code);

                String response = read(connection.getInputStream());
                JSONObject json = new JSONObject(response);
                String encoded = findImage(json);
                if (encoded == null || encoded.isEmpty()) {
                    throw new IOException("A captura não contém imagem reconhecida.");
                }

                if (encoded.startsWith("data:")) {
                    int comma = encoded.indexOf(',');
                    if (comma >= 0) encoded = encoded.substring(comma + 1);
                }

                byte[] bytes = android.util.Base64.decode(encoded,
                        android.util.Base64.DEFAULT);
                Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                if (bitmap == null) throw new IOException("Imagem inválida.");

                runOnUiThread(() -> {
                    currentScreenshot = bitmap;
                    pageView.setImageBitmap(bitmap);
                    homeView.setVisibility(android.view.View.GONE);
                    pageView.setVisibility(android.view.View.VISIBLE);
                    setStatus("Página carregada · Lightpanda", true);
                });
            } catch (Exception exception) {
                runOnUiThread(() -> setStatus(
                        "Comando enviado, mas a captura da página não ficou disponível.", false));
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
    }

    private String findImage(JSONObject object) {
        String[] keys = {"screenshot", "image", "base64", "data", "jpeg", "png"};
        for (String key : keys) {
            Object value = object.opt(key);
            if (value instanceof String && ((String) value).length() > 100) {
                return (String) value;
            }
            if (value instanceof JSONObject) {
                String nested = findImage((JSONObject) value);
                if (nested != null) return nested;
            }
        }
        return null;
    }

    private void testConnection() {
        if (!ready()) return;
        setStatus("Testando conexão…", true);

        io.execute(() -> {
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL(apiBase + "/api/status").openConnection();
                connection.setConnectTimeout(12000);
                connection.setReadTimeout(15000);
                connection.setRequestProperty("Accept", "application/json");
                connection.setRequestProperty("Authorization",
                        "Bearer " + prefs.getString("session_token", ""));

                int code = connection.getResponseCode();
                String response = read(code < 400
                        ? connection.getInputStream()
                        : connection.getErrorStream());

                if (code == 401) {
                    runOnUiThread(() -> setStatus(
                            "Token recusado. Confira o token informado.", false));
                    return;
                }
                if (code < 200 || code >= 300) {
                    runOnUiThread(() -> setStatus(
                            "Serviço indisponível no momento (HTTP " + code + ").", false));
                    return;
                }

                JSONObject data = new JSONObject(response);
                JSONObject engine = data.optJSONObject("engine");
                boolean available = engine != null && engine.optBoolean("available", false);
                runOnUiThread(() -> setStatus(
                        available ? "Conexão confirmada · Lightpanda disponível"
                                : "API respondeu, mas o motor não informou disponibilidade.",
                        available));
            } catch (Exception exception) {
                runOnUiThread(() -> setStatus(
                        "Não foi possível testar a conexão neste momento.", false));
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
    }

    private String read(InputStream input) throws Exception {
        if (input == null) return "";
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int count;
        while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
        return new String(output.toByteArray(), StandardCharsets.UTF_8);
    }

    private void setStatus(String message, boolean positive) {
        if (status != null) status.setText(message);
        if (connectionDot != null) {
            connectionDot.setTextColor(positive ? LIME : MUTED);
        }
    }

    @Override
    public void onBackPressed() {
        if (pageView != null && pageView.getVisibility() == android.view.View.VISIBLE) {
            showHome();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdownNow();
    }
}
