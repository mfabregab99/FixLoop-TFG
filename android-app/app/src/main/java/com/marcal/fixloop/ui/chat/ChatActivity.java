package com.marcal.fixloop.ui.chat;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.RatingBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.marcal.fixloop.R;
import com.marcal.fixloop.model.AuthResponse;
import com.marcal.fixloop.model.ChatHistoryRequest;
import com.marcal.fixloop.model.ChatStateResponse;
import com.marcal.fixloop.model.Message;
import com.marcal.fixloop.model.MessageRequest;
import com.marcal.fixloop.model.RatingRequest;
import com.marcal.fixloop.model.UpdateRequestStatusRequest;
import com.marcal.fixloop.network.RetrofitClient;
import com.marcal.fixloop.utils.SessionManager;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Activitat principal del xat (pantalla de conversa)
 * Gestiona la visualització de missatges, l'enviament i el refresc automàtic, la màquina d'estats
 * de la reparació associada i el flux de valoració del reparador en completar la feina.
 */
public class ChatActivity extends AppCompatActivity {

    // Constants per als intents
    public static final String EXTRA_CHAT_ID = "CHAT_ID";
    public static final String EXTRA_OTHER_NAME = "OTHER_USER_NAME";

    private int chatId;
    private String otherUserName;
    private int myUserId;

    private RecyclerView rvMessages;
    private EditText etMessage;
    private ImageButton btnSend;
    private ChatAdapter adapter;
    private List<Message> messagesList = new ArrayList<>();

    // Elements de la barra d'estat
    private LinearLayout layoutStatusBar;
    private TextView tvRequestStatus;
    private Button btnStatusAction;
    private Button btnStatusSecondary;

    // Variables per a la paginació i refresc
    private int lastMessageId = 0;
    private Handler handler = new Handler(Looper.getMainLooper());
    private Runnable refreshRunnable;
    private static final int REFRESH_INTERVAL = 3000; // 3 segons

    // Semàfor per evitar Race Conditions
    private boolean isLoading = false;

    private int currentRequestId = 0;
    private int currentRepairerId = 0;
    private int ratedDialogShownForRequestId = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat);

        // Recuperar dades de l'intent
        // Utilitzem les constants definides
        chatId = getIntent().getIntExtra("CHAT_ID", -1);
        otherUserName = getIntent().getStringExtra("NOM_ALTRE");

        SessionManager session = new SessionManager(this);
        myUserId = session.getUserId();

        if (chatId == -1) {
            Toast.makeText(this, "Error: No s'ha pogut carregar el xat", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        // Configurar UI
        TextView tvTitle = findViewById(R.id.tvChatTitle);
        tvTitle.setText(otherUserName != null ? otherUserName : "Xat");

        layoutStatusBar = findViewById(R.id.layoutStatusBar);
        tvRequestStatus = findViewById(R.id.tvRequestStatus);
        btnStatusAction = findViewById(R.id.btnStatusAction);
        btnStatusSecondary = findViewById(R.id.btnStatusSecondary);

        rvMessages = findViewById(R.id.rvMessages);
        etMessage = findViewById(R.id.etMessage);
        btnSend = findViewById(R.id.btnSend);

        // Configuració del RecyclerView
        LinearLayoutManager layoutManager = new LinearLayoutManager(this);
        layoutManager.setStackFromEnd(true);
        rvMessages.setLayoutManager(layoutManager);

        adapter = new ChatAdapter(this, messagesList, myUserId);
        rvMessages.setAdapter(adapter);

        // Listener Enviar
        btnSend.setOnClickListener(v -> sendMessage());

        // Iniciar cicle de refresc
        setupAutoRefresh();
    }

    /**
     * Consulta l'estat actual de la sol·licitud associada al xat i si ja ha estat valorada.
     */
    private void loadChatState() {
        android.util.Log.d("FIXLOOP_CHAT", "Cridant getChatState chatId=" + chatId + ", myUserId=" + myUserId);
        RetrofitClient.getInstance().getMyApi().getChatState(new ChatHistoryRequest(chatId, 0))
                .enqueue(new Callback<ChatStateResponse>() {
                    @Override
                    public void onResponse(Call<ChatStateResponse> call, Response<ChatStateResponse> response) {
                        if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                            updateStatusBarUI(response.body());
                        }
                    }

                    @Override
                    public void onFailure(Call<ChatStateResponse> call, Throwable t) {
                        android.util.Log.e("FIXLOOP_CHAT", "Error getChatState", t);
                    }
                });
    }

    /**
     * Actualitza la barra d'estat i els botons d'acció disponibles segons el rol
     * (client o reparador) i la fase de la sol·licitud.
     */
    private void updateStatusBarUI(ChatStateResponse state) {
        if (state.getRequestId() <= 0 || state.getRequestStatus() == null) {
            layoutStatusBar.setVisibility(View.GONE);
            return;
        }

        layoutStatusBar.setVisibility(View.VISIBLE);
        boolean isClient = (myUserId == state.getClientId());
        boolean isRepairer = (myUserId == state.getRepairerId());
        String estat = state.getRequestStatus();

        // Amaguem els botons per defecte abans de configurar l'estat actual
        btnStatusAction.setVisibility(View.GONE);
        btnStatusSecondary.setVisibility(View.GONE);

        switch (estat) {
            case "oberta":
                tvRequestStatus.setText("Estat: Oberta");
                if (isRepairer) {
                    btnStatusAction.setText("Acceptar feina");
                    btnStatusAction.setVisibility(View.VISIBLE);
                    btnStatusAction.setOnClickListener(v -> changeStatus("acceptar_reparador"));
                }
                break;

            case "pendent_confirmacio":
                tvRequestStatus.setText("Estat: Pendent de confirmació");
                if (isClient) {
                    btnStatusAction.setText("Confirmar");
                    btnStatusAction.setVisibility(View.VISIBLE);
                    btnStatusAction.setOnClickListener(v -> changeStatus("confirmar_client"));

                    btnStatusSecondary.setText("Rebutjar");
                    btnStatusSecondary.setVisibility(View.VISIBLE);
                    btnStatusSecondary.setOnClickListener(v -> changeStatus("rebutjar_client"));
                }
                break;

            case "en_proces":
                tvRequestStatus.setText("Estat: En procés");
                if (isRepairer) {
                    btnStatusAction.setText("Marcar feta");
                    btnStatusAction.setVisibility(View.VISIBLE);
                    btnStatusAction.setOnClickListener(v -> changeStatus("tancar_reparador"));
                }
                break;

            case "pendent_tancament":
                tvRequestStatus.setText("Estat: Pendent de tancament");
                if (isClient) {
                    btnStatusAction.setText("Completar");
                    btnStatusAction.setVisibility(View.VISIBLE);
                    btnStatusAction.setOnClickListener(v -> changeStatus("completar_client"));
                }
                break;

            case "completada":
                tvRequestStatus.setText("Estat: Completada");
                if (isClient && !state.isAlreadyRated() && ratedDialogShownForRequestId != state.getRequestId()) {
                    ratedDialogShownForRequestId = state.getRequestId();
                    showRatingDialog(state.getRequestId(), state.getRepairerId());
                }
                break;

            default:
                tvRequestStatus.setText("Estat: " + estat);
                break;
        }
    }

    /**
     * Envia una acció de transició d'estat al backend i refresca la UI en rebre confirmació.
     */
    private void changeStatus(String action) {
        btnStatusAction.setEnabled(false);
        btnStatusSecondary.setEnabled(false);

        UpdateRequestStatusRequest req = new UpdateRequestStatusRequest(chatId, myUserId, action);
        RetrofitClient.getInstance().getMyApi().updateRequestStatus(req)
                .enqueue(new Callback<AuthResponse>() {
                    @Override
                    public void onResponse(Call<AuthResponse> call, Response<AuthResponse> response) {
                        btnStatusAction.setEnabled(true);
                        btnStatusSecondary.setEnabled(true);

                        if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                            Toast.makeText(ChatActivity.this, "Estat actualitzat", Toast.LENGTH_SHORT).show();
                            loadChatState();
                        } else {
                            Toast.makeText(ChatActivity.this, "No s'ha pogut actualitzar l'estat", Toast.LENGTH_SHORT).show();
                        }
                    }

                    @Override
                    public void onFailure(Call<AuthResponse> call, Throwable t) {
                        btnStatusAction.setEnabled(true);
                        btnStatusSecondary.setEnabled(true);
                        Toast.makeText(ChatActivity.this, "Error de xarxa", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    /**
     * Mostra un diàleg amb puntuació (1-5 estrelles) i comentari opcional per valorar el reparador
     */
    private void showRatingDialog(int requestId, int repairerId) {
        if (isFinishing() || isDestroyed() || requestId <= 0 || repairerId <= 0) return;

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad, pad, 0);

        RatingBar ratingBar = new RatingBar(this, null, android.R.attr.ratingBarStyle);
        ratingBar.setNumStars(5);
        ratingBar.setStepSize(1f);
        ratingBar.setRating(5f);
        LinearLayout.LayoutParams rbParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        rbParams.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        container.addView(ratingBar, rbParams);

        EditText etComment = new EditText(this);
        etComment.setHint("Comentari opcional...");
        etComment.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        etComment.setMinLines(2);
        etComment.setMaxLines(4);
        LinearLayout.LayoutParams etParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        etParams.topMargin = pad / 2;
        container.addView(etComment, etParams);

        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Valora el reparador")
                .setMessage("Com ha anat la reparació?")
                .setView(container)
                .setCancelable(false)
                .setPositiveButton("Enviar", (dialog, which) -> {
                    int stars = Math.round(ratingBar.getRating());
                    if (stars < 1) stars = 1;
                    String comment = etComment.getText().toString().trim();
                    submitRating(requestId, repairerId, stars, comment);
                })
                .setNegativeButton("Més tard", null)
                .show();
    }

    /**
     * Envia la valoració a l'API. Si falla, allibera el control local per permetre reintentar-ho
     */
    private void submitRating(int requestId, int repairerId, int stars, String comment) {
        RatingRequest request = new RatingRequest(requestId, myUserId, repairerId, stars, comment);
        RetrofitClient.getInstance().getMyApi().createRating(request)
                .enqueue(new Callback<AuthResponse>() {
                    @Override
                    public void onResponse(Call<AuthResponse> call, Response<AuthResponse> response) {
                        if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                            Toast.makeText(ChatActivity.this, "Gràcies per la valoració!", Toast.LENGTH_SHORT).show();
                            loadChatState();
                        } else {
                            String msg = (response.body() != null && response.body().getMessage() != null)
                                    ? response.body().getMessage()
                                    : "No s'ha pogut guardar la valoració";
                            Toast.makeText(ChatActivity.this, msg, Toast.LENGTH_LONG).show();
                            ratedDialogShownForRequestId = -1;
                        }
                    }

                    @Override
                    public void onFailure(Call<AuthResponse> call, Throwable t) {
                        Toast.makeText(ChatActivity.this, "Error de xarxa en enviar la valoració", Toast.LENGTH_SHORT).show();
                        ratedDialogShownForRequestId = -1;
                    }
                });
    }

    /**
     * Descarrega missatges del servidor
     * Si lastMessageId és 0, descarrega l'historial
     * Si és > 0, descarrega només els nous
     */
    private void loadMessages() {
        if (isLoading) return; // Si ja està treballant, sortim
        isLoading = true;

        RetrofitClient.getInstance().getMyApi().getMessages(new ChatHistoryRequest(chatId, lastMessageId))
                .enqueue(new Callback<List<Message>>() {
                    @Override
                    public void onResponse(Call<List<Message>> call, Response<List<Message>> response) {
                        isLoading = false; // Alliberem semàfor

                        if (response.isSuccessful() && response.body() != null) {
                            List<Message> newMessages = response.body();

                            if (!newMessages.isEmpty()) {
                                // Filtratge extra de seguretat per evitar duplicats per error de xarxa
                                List<Message> trulyNewMessages = new ArrayList<>();
                                for (Message m : newMessages) {
                                    if (m.getId() > lastMessageId) {
                                        trulyNewMessages.add(m);
                                    }
                                }

                                if (!trulyNewMessages.isEmpty()) {
                                    messagesList.addAll(trulyNewMessages);
                                    adapter.notifyItemRangeInserted(messagesList.size() - trulyNewMessages.size(), trulyNewMessages.size());

                                    // Scroll automàtic al final
                                    rvMessages.scrollToPosition(messagesList.size() - 1);

                                    // Actualitzem el cursor
                                    lastMessageId = messagesList.get(messagesList.size() - 1).getId();
                                }
                            }
                        }
                    }

                    @Override
                    public void onFailure(Call<List<Message>> call, Throwable t) {
                        isLoading = false;
                        // Error silenciós en el refresc automàtic
                    }
                });
    }

    /**
     * Envia el missatge escrit a l'API i força la recàrrega immediata
     */
    private void sendMessage() {
        String text = etMessage.getText().toString().trim();
        if (text.isEmpty()) return;

        etMessage.setText(""); // Neteja ràpida

        MessageRequest request = new MessageRequest(chatId, myUserId, text);

        RetrofitClient.getInstance().getMyApi().sendMessage(request).enqueue(new Callback<AuthResponse>() {
            @Override
            public void onResponse(Call<AuthResponse> call, Response<AuthResponse> response) {
                if (response.isSuccessful()) {
                    // Forcem una recàrrega immediata per veure el nostre missatge
                    loadMessages();
                } else {
                    Toast.makeText(ChatActivity.this, "Error enviant missatge", Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFailure(Call<AuthResponse> call, Throwable t) {
                Toast.makeText(ChatActivity.this, "Error de xarxa", Toast.LENGTH_SHORT).show();
            }
        });
    }

    /**
     * Configura la tasca periòdica per refrescar els missatges cada 3 segons.
     */
    private void setupAutoRefresh() {
        refreshRunnable = new Runnable() {
            @Override
            public void run() {
                loadMessages();
                handler.postDelayed(this, REFRESH_INTERVAL);
            }
        };
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadChatState();
        // Activem el refresc quan l'usuari mira la pantalla
        handler.post(refreshRunnable);
    }

    @Override
    protected void onPause() {
        super.onPause();
        // Parem el refresc per estalviar recursos
        handler.removeCallbacks(refreshRunnable);
    }
}