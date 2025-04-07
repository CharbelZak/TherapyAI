package com.example.therapyai.ui.adapters;

import android.content.Context;
import android.content.res.Resources;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.therapyai.R;
import com.example.therapyai.data.local.models.CardItem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class SessionCardAdapter extends RecyclerView.Adapter<SessionCardAdapter.CardViewHolder> {
    private List<CardItem> cardItems;
    private List<CardItem> allCardItems;
    private Context context;
    private boolean isEditMode = false;

    public interface OnCardInteractionListener {
        void onCardClick(int position);
        void onCardLongClick(int position);
        void onDeleteClick(int position);
        void onEditClick(int position);
        void onDragHandle(RecyclerView.ViewHolder viewHolder);
    }

    private OnCardInteractionListener listener;

    public SessionCardAdapter(Context context, OnCardInteractionListener listener) {
        this.context = context;
        this.cardItems = new ArrayList<>();
        this.allCardItems = new ArrayList<>();
        this.listener = listener;
    }

    @NonNull
    @Override
    public CardViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_card_session, parent, false);
        return new CardViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull CardViewHolder holder, int position) {
        CardItem item = cardItems.get(position);

        // Set basic content
        holder.titleTextView.setText(item.getTitle());
        holder.descriptionTextView.setText(item.getDescription());

        // Configure visibility based on edit mode
        holder.dragHandle.setVisibility(isEditMode ? View.VISIBLE : View.GONE);
        holder.editButton.setVisibility(isEditMode ? View.VISIBLE : View.GONE);
        holder.deleteButton.setVisibility(isEditMode ? View.VISIBLE : View.GONE);
        holder.checkBox.setVisibility(isEditMode ? View.VISIBLE : View.GONE);

        TypedValue typedValue = new TypedValue();
        Resources.Theme theme = context.getTheme();
        theme.resolveAttribute(R.attr.colorPrimaryBackground, typedValue, true);
        @ColorInt int colorPriBackground = typedValue.data;
        theme.resolveAttribute(R.attr.colorSecondaryBackground, typedValue, true);
        @ColorInt int colorSecBackground = typedValue.data;
        theme.resolveAttribute(R.attr.colorOnPrimaryBackground, typedValue, true);
        @ColorInt int colorOnPrimaryBackground = typedValue.data;


        if (holder.dragHandle.getDrawable() != null) {
            holder.dragHandle.getDrawable().setTint(colorOnPrimaryBackground);
        }
        if (holder.editButton.getDrawable() != null) {
            holder.editButton.getDrawable().setTint(colorOnPrimaryBackground);
        }
        if (holder.deleteButton.getDrawable() != null) {
            holder.deleteButton.getDrawable().setTint(colorOnPrimaryBackground);
        }

        // Set selection state
        holder.checkBox.setChecked(item.isSelected());
        holder.itemView.setBackgroundColor(item.isSelected() && isEditMode ?
                colorSecBackground : colorPriBackground);

        // Set click listeners
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onCardClick(position);
            }
        });

        holder.checkBox.setOnClickListener(v -> {
            if (listener != null) {
                listener.onCardClick(position);
            }
        });

        holder.itemView.setOnLongClickListener(v -> {
            if (listener != null) {
                listener.onCardLongClick(position);
                return true;
            }
            return false;
        });

        holder.dragHandle.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN && listener != null) {
                listener.onDragHandle(holder);
            }
            return false;
        });

        holder.editButton.setOnClickListener(v -> {
            if (listener != null) {
                listener.onEditClick(position);
            }
        });

        holder.deleteButton.setOnClickListener(v -> {
            if (listener != null) {
                listener.onDeleteClick(position);
            }
        });
    }

    @Override
    public int getItemCount() {
        return cardItems.size();
    }

    public void setEditMode(boolean editMode) {
        if (!editMode) {
            // Clear all selections when exiting edit mode
            for (CardItem item : cardItems) {
                item.setSelected(false);
            }
        }
        this.isEditMode = editMode;
        notifyDataSetChanged();
    }

    public boolean isEditMode() {
        return isEditMode;
    }

    public void toggleSelection(int position) {
        if (isEditMode && position < cardItems.size()) {
            cardItems.get(position).setSelected(!cardItems.get(position).isSelected());
            notifyItemChanged(position);
        }
    }

    public void selectItem(int position) {
        if (position < cardItems.size()) {
            cardItems.get(position).setSelected(true);
            notifyItemChanged(position);
        }
    }

    public List<CardItem> getSelectedItems() {
        List<CardItem> selectedItems = new ArrayList<>();
        for (CardItem item : cardItems) {
            if (item.isSelected()) {
                selectedItems.add(item);
            }
        }
        return selectedItems;
    }

    public boolean hasSelectedItems() {
        for (CardItem item : cardItems) {
            if (item.isSelected()) {
                return true;
            }
        }
        return false;
    }

    public void removeSelectedItems() {
        for (int i = cardItems.size() - 1; i >= 0; i--) {
            if (cardItems.get(i).isSelected()) {
                cardItems.remove(i);
                notifyItemRemoved(i);
            }
        }
    }



    public void swapItems(int fromPosition, int toPosition) {
        if (fromPosition < toPosition) {
            for (int i = fromPosition; i < toPosition; i++) {
                Collections.swap(cardItems, i, i + 1);
            }
        } else {
            for (int i = fromPosition; i > toPosition; i--) {
                Collections.swap(cardItems, i, i - 1);
            }
        }
        notifyItemMoved(fromPosition, toPosition);
    }

    public void filter(String query) {
        cardItems.clear();
        if (query == null || query.trim().isEmpty()) {
            // show all
            cardItems.addAll(allCardItems);
        } else {
            String lowerCaseQuery = query.toLowerCase();
            for (CardItem item : allCardItems) {
                if (item.getTitle().toLowerCase().contains(lowerCaseQuery)
                        || item.getDescription().toLowerCase().contains(lowerCaseQuery)) {
                    cardItems.add(item);
                }
            }
        }
        notifyDataSetChanged();
    }

    public void filterCategory(String query) {
        cardItems.clear();
        if (query == null || query.trim().isEmpty()) {
            // show all
            cardItems.addAll(allCardItems);
        } else {
            String lowerCaseQuery = query.toLowerCase();
            for (CardItem item : allCardItems) {
                if (item.getCategory().toLowerCase().contains(lowerCaseQuery)) {
                    cardItems.add(item);
                }
            }
        }
        notifyDataSetChanged();
    }

    public void addItem(CardItem item) {
        allCardItems.add(item);
        cardItems.add(item);
        notifyItemInserted(cardItems.size() - 1);
    }

    public void removeItem(int position) {
        if (position < cardItems.size()) {
            CardItem item = cardItems.get(position);
            allCardItems.remove(item);
            cardItems.remove(position);
            notifyItemRemoved(position);
        }
    }


    public CardItem getItem(int position) {
        return position < cardItems.size() ? cardItems.get(position) : null;
    }

    public List<CardItem> getAllItems() {
        return new ArrayList<>(allCardItems);
    }

    static class CardViewHolder extends RecyclerView.ViewHolder {
        TextView titleTextView;
        TextView descriptionTextView;
        ImageView dragHandle;
        ImageButton editButton;
        ImageButton deleteButton;
        CheckBox checkBox;

        public CardViewHolder(@NonNull View itemView) {
            super(itemView);
            titleTextView = itemView.findViewById(R.id.titleTextView);
            descriptionTextView = itemView.findViewById(R.id.descriptionTextView);
            dragHandle = itemView.findViewById(R.id.dragHandle);
            editButton = itemView.findViewById(R.id.editButton);
            deleteButton = itemView.findViewById(R.id.deleteButton);
            checkBox = itemView.findViewById(R.id.checkBox);

        }
    }
}

