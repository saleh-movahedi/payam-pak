package ir.payampak.app.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import ir.payampak.app.R;
import ir.payampak.app.data.RecycleBin;
import ir.payampak.app.util.Formatters;

/** Rows of the recycle bin: sender, time left, restore and delete now. */
public class RecycleAdapter extends RecyclerView.Adapter<RecycleAdapter.ViewHolder> {

    private static final int[] AVATAR_COLORS = {
            Color.parseColor("#0F766E"),
            Color.parseColor("#1D4ED8"),
            Color.parseColor("#B45309"),
            Color.parseColor("#7E22CE"),
            Color.parseColor("#BE123C"),
            Color.parseColor("#15803D")
    };

    public interface Listener {
        void onRestore(RecycleBin.Entry entry);

        void onDeleteNow(RecycleBin.Entry entry);

        void onOpen(RecycleBin.Entry entry);
    }

    private final Listener listener;
    private final List<RecycleBin.Entry> items = new ArrayList<>();

    public RecycleAdapter(Listener listener) {
        this.listener = listener;
    }

    public void submitList(List<RecycleBin.Entry> entries) {
        items.clear();
        items.addAll(entries);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_recycle, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        RecycleBin.Entry entry = items.get(position);
        Context context = holder.itemView.getContext();
        String display = TextUtils.isEmpty(entry.sms.address)
                ? context.getString(R.string.unknown_sender)
                : Formatters.phone(entry.sms.address);

        holder.sender.setText(display);
        holder.avatar.setText(Formatters.initial(display));
        int colorIndex = (entry.sms.address.hashCode() & 0x7fffffff) % AVATAR_COLORS.length;
        holder.avatar.setBackgroundTintList(ColorStateList.valueOf(AVATAR_COLORS[colorIndex]));

        holder.deletedAt.setText(context.getString(R.string.recycle_deleted_at,
                Formatters.numericDateTime(entry.deletedAt)));
        long seconds = (entry.remainingMs(System.currentTimeMillis()) + 999L) / 1000L;
        String clock = String.format(Locale.US, "%d:%02d", seconds / 60, seconds % 60);
        holder.remaining.setText(context.getString(R.string.recycle_remaining,
                Formatters.fa(clock)));

        holder.restore.setOnClickListener(v -> listener.onRestore(entry));
        holder.deleteNow.setOnClickListener(v -> listener.onDeleteNow(entry));
        holder.itemView.setOnClickListener(v -> listener.onOpen(entry));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static final class ViewHolder extends RecyclerView.ViewHolder {
        final TextView avatar;
        final TextView sender;
        final TextView deletedAt;
        final TextView remaining;
        final MaterialButton restore;
        final MaterialButton deleteNow;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            avatar = itemView.findViewById(R.id.avatar);
            sender = itemView.findViewById(R.id.sender);
            deletedAt = itemView.findViewById(R.id.deletedAt);
            remaining = itemView.findViewById(R.id.remaining);
            restore = itemView.findViewById(R.id.btnRestore);
            deleteNow = itemView.findViewById(R.id.btnDeleteNow);
        }
    }
}
