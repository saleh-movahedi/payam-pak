package ir.payampak.app.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

import ir.payampak.app.R;
import ir.payampak.app.data.SmsItem;
import ir.payampak.app.util.Formatters;

/**
 * Shows sender, time and read state only. The SMS body is never part of a row,
 * so opening the list never shows or marks a message as read.
 */
public class SmsAdapter extends RecyclerView.Adapter<SmsAdapter.ViewHolder> {

    private static final int[] AVATAR_COLORS = {
            Color.parseColor("#0F766E"),
            Color.parseColor("#1D4ED8"),
            Color.parseColor("#B45309"),
            Color.parseColor("#7E22CE"),
            Color.parseColor("#BE123C"),
            Color.parseColor("#15803D")
    };

    public interface Listener {
        void onDelete(SmsItem item);

        void onMarkRead(SmsItem item);

        void onOpen(SmsItem item);

        void onPreview(SmsItem item, View anchor);
    }

    private final Listener listener;
    private final List<SmsItem> items = new ArrayList<>();

    public SmsAdapter(Listener listener) {
        this.listener = listener;
    }

    public void submitList(List<SmsItem> newItems) {
        final List<SmsItem> next = new ArrayList<>(newItems);
        DiffUtil.DiffResult diff = DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override
            public int getOldListSize() {
                return items.size();
            }

            @Override
            public int getNewListSize() {
                return next.size();
            }

            @Override
            public boolean areItemsTheSame(int oldPosition, int newPosition) {
                return items.get(oldPosition).id == next.get(newPosition).id;
            }

            @Override
            public boolean areContentsTheSame(int oldPosition, int newPosition) {
                return items.get(oldPosition).equals(next.get(newPosition));
            }
        });
        items.clear();
        items.addAll(next);
        diff.dispatchUpdatesTo(this);
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_sms, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        SmsItem item = items.get(position);
        Context context = holder.itemView.getContext();
        String display = TextUtils.isEmpty(item.address)
                ? context.getString(R.string.unknown_sender)
                : Formatters.phone(item.address);

        holder.sender.setText(display);
        holder.time.setText(Formatters.dateTime(context, item.date));
        holder.badge.setVisibility(item.read ? View.GONE : View.VISIBLE);
        holder.markRead.setVisibility(item.read ? View.GONE : View.VISIBLE);
        holder.avatar.setText(Formatters.initial(display));

        holder.avatar.setBackgroundTintList(ColorStateList.valueOf(avatarColor(item.address)));

        holder.delete.setOnClickListener(v -> listener.onDelete(item));
        holder.markRead.setOnClickListener(v -> listener.onMarkRead(item));
        holder.itemView.setOnClickListener(v -> listener.onOpen(item));
        holder.itemView.setOnLongClickListener(v -> {
            listener.onPreview(item, v);
            return true;
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    public SmsItem getItemAt(int position) {
        if (position < 0 || position >= items.size()) {
            return null;
        }
        return items.get(position);
    }

    static int avatarColor(String address) {
        int colorIndex = (address.hashCode() & 0x7fffffff) % AVATAR_COLORS.length;
        return AVATAR_COLORS[colorIndex];
    }

    static final class ViewHolder extends RecyclerView.ViewHolder {
        final TextView avatar;
        final TextView sender;
        final TextView time;
        final TextView badge;
        final ImageButton markRead;
        final ImageButton delete;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            avatar = itemView.findViewById(R.id.avatar);
            sender = itemView.findViewById(R.id.sender);
            time = itemView.findViewById(R.id.time);
            badge = itemView.findViewById(R.id.badge);
            markRead = itemView.findViewById(R.id.btnMarkRead);
            delete = itemView.findViewById(R.id.btnDelete);
        }
    }
}
