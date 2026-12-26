package ir.payampak.app.ui;

import android.content.Context;
import android.content.res.ColorStateList;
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

/** Lists archived SMS. Each row can open the message or move it back to the inbox list. */
public class ArchiveAdapter extends RecyclerView.Adapter<ArchiveAdapter.ViewHolder> {

    public interface Listener {
        void onUnarchive(SmsItem item);

        void onOpen(SmsItem item);
    }

    private final Listener listener;
    private final List<SmsItem> items = new ArrayList<>();

    public ArchiveAdapter(Listener listener) {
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
        holder.avatar.setText(Formatters.initial(display));
        holder.avatar.setBackgroundTintList(ColorStateList.valueOf(SmsAdapter.avatarColor(item.address)));

        holder.unarchive.setImageResource(R.drawable.ic_unarchive);
        holder.unarchive.setContentDescription(context.getString(R.string.unarchive));
        holder.unarchive.setTooltipText(context.getString(R.string.unarchive));
        holder.unarchive.setOnClickListener(v -> listener.onUnarchive(item));
        holder.delete.setVisibility(View.GONE);
        holder.itemView.setOnClickListener(v -> listener.onOpen(item));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static final class ViewHolder extends RecyclerView.ViewHolder {
        final TextView avatar;
        final TextView sender;
        final TextView time;
        final TextView badge;
        final ImageButton unarchive;
        final ImageButton delete;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            avatar = itemView.findViewById(R.id.avatar);
            sender = itemView.findViewById(R.id.sender);
            time = itemView.findViewById(R.id.time);
            badge = itemView.findViewById(R.id.badge);
            unarchive = itemView.findViewById(R.id.btnMarkRead);
            delete = itemView.findViewById(R.id.btnDelete);
        }
    }
}
