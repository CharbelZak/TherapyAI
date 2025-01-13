package com.example.therapyai.ui.fragments.therapist;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.Animation;
import android.view.animation.TranslateAnimation;
import android.widget.CheckBox;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import com.example.therapyai.R;
import com.example.therapyai.data.models.CardItem;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

public class CardAdapter extends RecyclerView.Adapter<CardAdapter.CardViewHolder> {
    private List<CardItem> cardItems;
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

    public CardAdapter(Context context, OnCardInteractionListener listener) {
        this.context = context;
        this.cardItems = new ArrayList<>();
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

    public void removeItem(int position) {
        if (position < cardItems.size()) {
            cardItems.remove(position);
            notifyItemRemoved(position);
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

    public void addItem(CardItem item) {
        cardItems.add(item);
        notifyItemInserted(cardItems.size() - 1);
    }

    public CardItem getItem(int position) {
        return position < cardItems.size() ? cardItems.get(position) : null;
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
//public class CardAdapter extends RecyclerView.Adapter<CardAdapter.CardViewHolder> {
//    private List<CardItem> cardItems;
//    private Context context;
//
//    public CardAdapter(Context context) {
//        this.context = context;
//        this.cardItems = new ArrayList<>();
//    }
//
//    @NonNull
//    @Override
//    public CardViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
//        View view = LayoutInflater.from(parent.getContext())
//                .inflate(R.layout.item_card_session, parent, false);
//        return new CardViewHolder(view);
//    }
//
//    @Override
//    public void onBindViewHolder(@NonNull CardViewHolder holder, int position) {
//        CardItem item = cardItems.get(position);
//        holder.titleTextView.setText(item.getTitle());
//        holder.descriptionTextView.setText(item.getDescription());
//    }
//
//    @Override
//    public int getItemCount() {
//        return cardItems.size();
//    }
//
//    public void removeItem(int position) {
//        cardItems.remove(position);
//        notifyItemRemoved(position);
//    }
//
//    public void addItem(CardItem item) {
//        cardItems.add(item);
//        notifyItemInserted(cardItems.size() - 1);
//    }
//
//    public static class CardViewHolder extends RecyclerView.ViewHolder {
//        TextView titleTextView;
//        TextView descriptionTextView;
//
//        public CardViewHolder(@NonNull View itemView) {
//            super(itemView);
//            titleTextView = itemView.findViewById(R.id.titleTextView);
//            descriptionTextView = itemView.findViewById(R.id.descriptionTextView);
//        }
//    }
//}

//
//
//
//
//public class CardAdapter extends RecyclerView.Adapter<CardAdapter.CardViewHolder> {
//
//    private List<CardItem> cardItems;
//    private boolean isEditMode = false; // tracks if we’re in the "shake/edit" mode
//    private OnCardListener onCardListener; // custom interface for click events, etc.
//
//    public CardAdapter(List<CardItem> cardItems, OnCardListener listener) {
//        this.cardItems = cardItems;
//        this.onCardListener = listener;
//    }
//
//    @NonNull
//    @Override
//    public CardViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
//        View view = LayoutInflater.from(parent.getContext())
//                .inflate(R.layout.item_card_session, parent, false);
//        return new CardViewHolder(view, onCardListener);
//    }
//
//    @Override
//    public void onBindViewHolder(@NonNull CardViewHolder holder, int position) {
//        CardItem item = cardItems.get(position);
//        holder.bind(item, isEditMode);
//    }
//
//    @Override
//    public int getItemCount() {
//        return cardItems.size();
//    }
//
//    // Switch between normal mode and edit mode
//    public void setEditMode(boolean editMode) {
//        this.isEditMode = editMode;
//        // Clear all selections if leaving edit mode
//        if (!editMode) {
//            for (CardItem item : cardItems) {
//                item.setSelected(false);
//            }
//        }
//        notifyDataSetChanged();
//    }
//
//    public boolean isEditMode() {
//        return isEditMode;
//    }
//
//    // For reorder logic
//    public void swapItems(int fromPosition, int toPosition) {
//        Collections.swap(cardItems, fromPosition, toPosition);
//        notifyItemMoved(fromPosition, toPosition);
//    }
//
//    // For deletion
//    public void removeItem(int position) {
//        if (position >= 0 && position < cardItems.size()) {
//            cardItems.remove(position);
//            notifyItemRemoved(position);
//        }
//    }
//
//    // Remove multiple selected items
//    public void removeSelectedItems() {
//        Iterator<CardItem> iterator = cardItems.iterator();
//        while (iterator.hasNext()) {
//            CardItem item = iterator.next();
//            if (item.isSelected()) {
//                iterator.remove();
//            }
//        }
//        notifyDataSetChanged();
//    }
//
//    public CardItem getItem(int position) {
//        return cardItems.get(position);
//    }
//
//    // Check if we have any selected items
//    public boolean hasSelectedItems() {
//        for (CardItem item : cardItems) {
//            if (item.isSelected()) return true;
//        }
//        return false;
//    }
//
//    // ViewHolder
//    static class CardViewHolder extends RecyclerView.ViewHolder {
//        private TextView titleTv, descTv;
//        private ImageView reorderGrip, editIcon, deleteIcon, checkmarkIcon, checkmarkPlaceHolder;
//        private OnCardListener onCardListener;
//        MaterialCardView rootCard;
//        int colorSurface;
//        int colorSurfaceVar;
//
//        CardViewHolder(@NonNull View itemView, OnCardListener listener) {
//            super(itemView);
//            titleTv = itemView.findViewById(R.id.cardTitle);
//            descTv = itemView.findViewById(R.id.cardDescription);
//            reorderGrip = itemView.findViewById(R.id.reorderGrip);
//            editIcon = itemView.findViewById(R.id.editIcon);
//            deleteIcon = itemView.findViewById(R.id.deleteIcon);
//            rootCard = (MaterialCardView) itemView;
//            checkmarkIcon = itemView.findViewById(R.id.checkmarkIcon);
//            checkmarkPlaceHolder = itemView.findViewById(R.id.checkmarkPlaceHolderIcon);
//
//            onCardListener = listener;
//
//            TypedValue typedValue = new TypedValue();
//            Resources.Theme theme = this.itemView.getContext().getTheme();
//            theme.resolveAttribute(com.google.android.material.R.attr.colorSurface, typedValue, true);
//            @ColorInt int colorSurface = typedValue.data;
//            theme.resolveAttribute(com.google.android.material.R.attr.colorSurfaceVariant, typedValue, true);
//            @ColorInt int colorSurfaceVar = typedValue.data;
//
//
//            // Normal card click
//            itemView.setOnClickListener(v -> {
//                int position = getAdapterPosition();
//                if (position != RecyclerView.NO_POSITION && onCardListener != null) {
//                    onCardListener.onCardClick(position);
//                }
//            });
//
//            // long-click
//            itemView.setOnLongClickListener(v -> {
//                int position = getAdapterPosition();
//                if (position != RecyclerView.NO_POSITION && onCardListener != null) {
//                    onCardListener.onCardLongClick(position);
//                }
//                return true;
//            });
//
//            // Edit icon click
//            editIcon.setOnClickListener(v -> {
//                int position = getAdapterPosition();
//                if (position != RecyclerView.NO_POSITION && onCardListener != null) {
//                    onCardListener.onEditClick(position);
//                }
//            });
//
//            // Delete icon click
//            deleteIcon.setOnClickListener(v -> {
//                int position = getAdapterPosition();
//                if (position != RecyclerView.NO_POSITION && onCardListener != null) {
//                    onCardListener.onDeleteClick(position);
//                }
//            });
//        }
//
//        void bind(CardItem item, boolean editMode) {
//            titleTv.setText(item.getTitle());
//            descTv.setText(item.getDescription());
//
//
//            // If we’re in edit mode, show reorder grip + icons + start shake animation (maybe)
//            if (editMode) {
//                reorderGrip.setVisibility(View.VISIBLE);
//                editIcon.setVisibility(View.VISIBLE);
//                checkmarkIcon.setVisibility(item.isSelected() ? View.VISIBLE : View.INVISIBLE);
//                checkmarkPlaceHolder.setVisibility(item.isSelected() ? View.INVISIBLE : View.VISIBLE);
//
//                rootCard.setCardBackgroundColor(item.isSelected()
//                        ? colorSurfaceVar
//                        : colorSurface
//                );
//
////                deleteIcon.setVisibility(View.VISIBLE);
////                startShakeAnimation(itemView);
//            } else {
//                reorderGrip.setVisibility(View.GONE);
//                editIcon.setVisibility(View.GONE);
//                checkmarkIcon.setVisibility(View.INVISIBLE);
//                checkmarkPlaceHolder.setVisibility(View.INVISIBLE);
//                rootCard.setCardBackgroundColor(colorSurface);
//
////                deleteIcon.setVisibility(View.GONE);
////                itemView.clearAnimation();
//            }
//        }
//
//        // Simple shake animation
//        private void startShakeAnimation(View view) {
//            Animation shake = new TranslateAnimation(-2, 2, 0, 0);
//            shake.setDuration(50);
//            shake.setRepeatMode(Animation.REVERSE);
//            shake.setRepeatCount(Animation.INFINITE);
//            view.startAnimation(shake);
//        }
//    }
//
//    public interface OnCardListener {
//        void onCardClick(int position);
//        void onCardLongClick(int position);
//        void onEditClick(int position);
//        void onDeleteClick(int position);
//    }
//}

