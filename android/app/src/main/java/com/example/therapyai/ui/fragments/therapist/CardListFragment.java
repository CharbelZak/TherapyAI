package com.example.therapyai.ui.fragments.therapist;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.view.MenuHost;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.therapyai.R;
import com.example.therapyai.data.models.CardItem;
import com.google.android.material.floatingactionbutton.FloatingActionButton;

import java.util.ArrayList;
import java.util.List;


public class CardListFragment extends Fragment implements CardAdapter.OnCardInteractionListener {
    private RecyclerView recyclerView;
    private CardAdapter adapter;
    private boolean isEditMode = false;
    private ItemTouchHelper itemTouchHelper;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_therapist_session_temp, container, false);

        setupRecyclerView(view);
        setupMenuProvider();
        setupBackPressHandler();

        return view;
    }

    private void setupRecyclerView(View view) {
        recyclerView = view.findViewById(R.id.cardRecyclerView);
        recyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));

        // Create adapter with the interaction listener
        adapter = new CardAdapter(requireContext(), this);
        recyclerView.setAdapter(adapter);

        // Remove default padding/margin
        recyclerView.setPadding(0, 0, 0, 0);
        recyclerView.setClipToPadding(true);

        // Add divider decoration
        recyclerView.addItemDecoration(new CardDividerDecoration(requireContext()));

        // Setup both swipe and drag functionality
        setupItemTouchHelper();

        // Add test items
        adapter.addItem(new CardItem("Title 1", "Description 1"));
        adapter.addItem(new CardItem("Title 2", "Description 2"));
    }

    private void setupItemTouchHelper() {
        ItemTouchHelper.SimpleCallback callback = new ItemTouchHelper.SimpleCallback(
                ItemTouchHelper.UP | ItemTouchHelper.DOWN,
                ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT
        ) {
            @Override
            public boolean onMove(@NonNull RecyclerView recyclerView,
                                  @NonNull RecyclerView.ViewHolder viewHolder,
                                  @NonNull RecyclerView.ViewHolder target) {
                // Only allow moving in edit mode
                if (isEditMode) {
                    int fromPos = viewHolder.getAdapterPosition();
                    int toPos = target.getAdapterPosition();
                    adapter.swapItems(fromPos, toPos);
                    return true;
                }
                return false;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
                int position = viewHolder.getAdapterPosition();

                // Only allow swipe actions in non-edit mode
                if (!isEditMode) {
                    if (direction == ItemTouchHelper.LEFT) {
                        // Show delete confirmation
                        showDeleteDialog(position);
                    } else if (direction == ItemTouchHelper.RIGHT) {
                        // Archive action
                        archiveItem(position);
                    }
                } else {
                    // Reset the swipe if in edit mode
                    adapter.notifyItemChanged(position);
                }

            }

            @Override
            public void onChildDraw(@NonNull Canvas c, @NonNull RecyclerView recyclerView,
                                    @NonNull RecyclerView.ViewHolder viewHolder,
                                    float dX, float dY, int actionState, boolean isCurrentlyActive) {
                // Only draw swipe backgrounds in non-edit mode
                if (actionState == ItemTouchHelper.ACTION_STATE_SWIPE && !isEditMode) {
                    View itemView = viewHolder.itemView;

                    // Draw red delete background for left swipe
                    if (dX < 0) {
                        Paint paint = new Paint();
                        paint.setColor(Color.rgb(244, 67, 54));
                        c.drawRect(
                                itemView.getRight() + dX,
                                itemView.getTop(),
                                itemView.getRight(),
                                itemView.getBottom(),
                                paint
                        );

                        // Draw delete icon
                        Drawable deleteIcon = ContextCompat.getDrawable(requireContext(), R.drawable.baseline_delete_forever_24);
                        if (deleteIcon != null) {
                            int iconSize = deleteIcon.getIntrinsicHeight();
                            int iconMargin = (itemView.getHeight() - iconSize) / 2;
                            int iconTop = itemView.getTop() + iconMargin;
                            int iconBottom = iconTop + iconSize;
                            int iconRight = itemView.getRight() - iconMargin;
                            int iconLeft = iconRight - iconSize;
                            deleteIcon.setBounds(iconLeft, iconTop, iconRight, iconBottom);
                            deleteIcon.draw(c);
                        }
                    }

                    // Draw archive background for right swipe
                    else if (dX > 0) {
                        Paint paint = new Paint();
                        paint.setColor(Color.rgb(76, 175, 80));
                        c.drawRect(
                                itemView.getLeft(),
                                itemView.getTop(),
                                itemView.getLeft() + dX,
                                itemView.getBottom(),
                                paint
                        );

                        // Draw archive icon
                        Drawable archiveIcon = ContextCompat.getDrawable(requireContext(), R.drawable.baseline_edit_24);
                        if (archiveIcon != null) {
                            int iconSize = archiveIcon.getIntrinsicHeight();
                            int iconMargin = (itemView.getHeight() - iconSize) / 2;
                            int iconTop = itemView.getTop() + iconMargin;
                            int iconBottom = iconTop + iconSize;
                            int iconLeft = itemView.getLeft() + iconMargin;
                            int iconRight = iconLeft + iconSize;
                            archiveIcon.setBounds(iconLeft, iconTop, iconRight, iconBottom);
                            archiveIcon.draw(c);
                        }
                    }
                }
                super.onChildDraw(c, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive);
            }

            @Override
            public int getMovementFlags(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder) {
                // In edit mode: only allow drag
                // In normal mode: only allow swipe
                int dragFlags = isEditMode ? (ItemTouchHelper.UP | ItemTouchHelper.DOWN) : 0;
                int swipeFlags = !isEditMode ? (ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT) : 0;
                return makeMovementFlags(dragFlags, swipeFlags);
            }

            @Override
            public void onSelectedChanged(@Nullable RecyclerView.ViewHolder viewHolder, int actionState) {
                super.onSelectedChanged(viewHolder, actionState);
                if (actionState == ItemTouchHelper.ACTION_STATE_DRAG) {
                    assert viewHolder != null;
                    viewHolder.itemView.setAlpha(0.9f);
                }
            }

            @Override
            public void clearView(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder) {
                super.clearView(recyclerView, viewHolder);
                viewHolder.itemView.setAlpha(1.0f);
            }

        };

        itemTouchHelper = new ItemTouchHelper(callback);
        itemTouchHelper.attachToRecyclerView(recyclerView);
    }



    private void setupMenuProvider() {
        MenuHost menuHost = requireActivity();
        menuHost.addMenuProvider(new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
                menuInflater.inflate(R.menu.menu_card_fragment, menu);
            }

            @Override
            public boolean onMenuItemSelected(@NonNull MenuItem menuItem) {
                if (menuItem.getItemId() == R.id.action_edit_cards) {
                    toggleEditMode();
                    return true;
                } else if (menuItem.getItemId() == R.id.action_delete) {
                    deleteSelectedItems();
                    return true;
                }
                return false;
            }

            @Override
            public void onPrepareMenu(@NonNull Menu menu) {
                MenuItem editItem = menu.findItem(R.id.action_edit_cards);
                MenuItem deleteItem = menu.findItem(R.id.action_delete);

                editItem.setIcon(isEditMode ?
                        R.drawable.baseline_done_all_24 :
                        R.drawable.baseline_edit_24);
                deleteItem.setVisible(isEditMode);
            }
        }, getViewLifecycleOwner());
    }

    private void setupBackPressHandler() {
        requireActivity().getOnBackPressedDispatcher().addCallback(
                getViewLifecycleOwner(),
                new OnBackPressedCallback(true) {
                    @Override
                    public void handleOnBackPressed() {
                        if (isEditMode) {
                            toggleEditMode();
                        } else {
                            setEnabled(false);
                            requireActivity().onBackPressed();
                        }
                    }
                }
        );
    }

    // Helper methods
    private void toggleEditMode() {
        isEditMode = !isEditMode;
        adapter.setEditMode(isEditMode);
        requireActivity().invalidateOptionsMenu();
    }

    private void showDeleteDialog(int position) {
        new AlertDialog.Builder(requireContext())
                .setTitle("Delete Item")
                .setMessage("Are you sure you want to delete this item?")
                .setPositiveButton("Delete", (dialog, which) -> {
                    adapter.removeItem(position);
                })
                .setNegativeButton("Cancel", (dialog, which) -> {
                    adapter.notifyItemChanged(position);
                })
                .show();
    }

    private void archiveItem(int position) {
        // Implement your archive logic here
        Toast.makeText(requireContext(), "Item archived", Toast.LENGTH_SHORT).show();
        adapter.removeItem(position);
    }

    private void deleteSelectedItems() {
        if (!adapter.hasSelectedItems()) {
            Toast.makeText(requireContext(), "No items selected", Toast.LENGTH_SHORT).show();
            return;
        }

        new AlertDialog.Builder(requireContext())
                .setTitle("Delete Selected")
                .setMessage("Are you sure you want to delete the selected items?")
                .setPositiveButton("Delete", (dialog, which) -> {
                    adapter.removeSelectedItems();
                    toggleEditMode();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // OnCardInteractionListener implementation
    @Override
    public void onCardClick(int position) {
        if (isEditMode) {
            adapter.toggleSelection(position);
        } else {
            // Handle normal click (e.g., open details)
            Toast.makeText(requireContext(), "Clicked: " + adapter.getItem(position).getTitle(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onCardLongClick(int position) {
        if (!isEditMode) {
            toggleEditMode();
            adapter.selectItem(position);
        }
    }

    @Override
    public void onDeleteClick(int position) {
        showDeleteDialog(position);
    }

    @Override
    public void onEditClick(int position) {
        // Implement edit action
        CardItem item = adapter.getItem(position);
        if (item != null) {
            Toast.makeText(requireContext(), "Edit: " + item.getTitle(),
                    Toast.LENGTH_SHORT).show();
        }
    }

//    @Override
//    public void onDragHandle(RecyclerView.ViewHolder viewHolder) {
//        if (isEditMode) {
//            viewHolder.itemView.startDragAndDrop(null, new View.DragShadowBuilder(viewHolder.itemView),
//                    viewHolder, 0);
//        }
//    }
    @Override
    public void onDragHandle(RecyclerView.ViewHolder viewHolder) {
        if (isEditMode) {
            // Start drag using ItemTouchHelper instead of native drag-and-drop
            itemTouchHelper.startDrag(viewHolder);
        }
    }
}

//public class CardListFragment extends Fragment {
//    private RecyclerView recyclerView;
//    private CardAdapter adapter;
//
//    @Override
//    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
//        View view = inflater.inflate(R.layout.fragment_therapist_session_temp, container, false);
//
//        recyclerView = view.findViewById(R.id.cardRecyclerView);
//        recyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));
//
//        adapter = new CardAdapter(requireContext());
//        recyclerView.setAdapter(adapter);
//
//        // Remove any default padding/margin from the RecyclerView
//        recyclerView.setPadding(0, 0, 0, 0);
//        recyclerView.setClipToPadding(true);
//
//        // Attach the swipe functionality
//        ItemTouchHelper itemTouchHelper = new ItemTouchHelper(new SwipeCallback(adapter, requireContext()));
//        itemTouchHelper.attachToRecyclerView(recyclerView);
//
//        recyclerView.addItemDecoration(new CardDividerDecoration(requireContext()));
//
//        // Add some test items
//        adapter.addItem(new CardItem("Title 1", "Description 1"));
//        adapter.addItem(new CardItem("Title 2", "Description 2"));
//
//        return view;
//    }
//}


//
//public class CardListFragment extends Fragment implements CardAdapter.OnCardListener {
//
//    private RecyclerView recyclerView;
//    private CardAdapter cardAdapter;
//    private List<CardItem> cardList;
//    private FloatingActionButton fabAddCard;
//
//    private boolean isEditMode = false; // track edit mode in the fragment
//
//    @Nullable
//    @Override
//    public View onCreateView(@NonNull LayoutInflater inflater,
//                             @Nullable ViewGroup container,
//                             @Nullable Bundle savedInstanceState) {
//        return inflater.inflate(R.layout.fragment_therapist_session_temp, container, false);
//
//    }
//
//    @Override
//    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
//        super.onViewCreated(view, savedInstanceState);
//        MenuHost menuHost = requireActivity();
//
//        menuHost.addMenuProvider(new MenuProvider() {
//            @Override
//            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
//                // Inflate the fragment-specific menu
//                menuInflater.inflate(R.menu.menu_card_fragment, menu);
//            }
//
//            @Override
//            public boolean onMenuItemSelected(@NonNull MenuItem menuItem) {
//                // Handle clicks on fragment’s menu items
//                if (menuItem.getItemId() == R.id.action_edit_cards) {
//                    // e.g., toggle edit mode
//                    toggleEditMode();
//                    return true;
//                } else if (menuItem.getItemId() == R.id.action_delete) {
//                    // Show confirm dialog
//                    confirmDeleteSelectedCards();
//                    return true;
//                }
//                return false;
//            }
//            @Override
//            public void onPrepareMenu(@NonNull Menu menu) {
//                // Called before showing menu; update icon & visibility
//                MenuItem toggleEditItem = menu.findItem(R.id.action_edit_cards);
//                MenuItem deleteItem = menu.findItem(R.id.action_delete);
//
//                if (isEditMode) {
//                    toggleEditItem.setIcon(R.drawable.baseline_done_all_24);
//                    deleteItem.setVisible(true);
//                } else {
//                    toggleEditItem.setIcon(R.drawable.baseline_edit_24);
//                    deleteItem.setVisible(false);
//                }
//            }
//        }, getViewLifecycleOwner(), Lifecycle.State.RESUMED);
//
//        recyclerView = view.findViewById(R.id.cardRecyclerView);
//        fabAddCard = view.findViewById(R.id.fabAddCard);
//
//        // Initialize data (could fetch from DB)
//        cardList = new ArrayList<>();
//        // Add some sample data
//        cardList.add(new CardItem("Title 1", "Description 1"));
//        cardList.add(new CardItem("Title 2", "Description 2"));
//        // etc.
//
//        cardAdapter = new CardAdapter(cardList, this);
//        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
//        recyclerView.setAdapter(cardAdapter);
//
//        // Hook up swipe logic
//        attachSwipeToRecyclerView();
//        attachSwipeAndDragHelper();
//
//        // FAB to add new card
//        fabAddCard.setOnClickListener(v -> {
//            // Start AddCardActivity
//            Intent intent = new Intent(getContext(), AddCardActivity.class);
//            startActivityForResult(intent, 100);
//            // handle result in onActivityResult or use a shared ViewModel approach
//        });
//
//    }
//
//    private void attachSwipeToRecyclerView() {
//        ItemTouchHelper.SimpleCallback swipeCallback = new ItemTouchHelper.SimpleCallback(
//                ItemTouchHelper.UP | ItemTouchHelper.DOWN, // reorder directions (we’ll override anyway)
//                ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT // swipe directions
//        ) {
//            // For reordering, we only want it when in edit mode
//            @Override
//            public boolean onMove(@NonNull RecyclerView recyclerView,
//                                  @NonNull RecyclerView.ViewHolder viewHolder,
//                                  @NonNull RecyclerView.ViewHolder target) {
//                if (cardAdapter.isEditMode()) {
//                    int fromPos = viewHolder.getAdapterPosition();
//                    int toPos = target.getAdapterPosition();
//                    cardAdapter.swapItems(fromPos, toPos);
//                    return true;
//                }
//                return false;
//            }
//
//            // For swipe (left to delete, right to edit)
//            @Override
//            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
//                int pos = viewHolder.getAdapterPosition();
//
//                if (direction == ItemTouchHelper.LEFT) {
//                    // Left swipe => delete
//                    cardAdapter.removeItem(pos);
//                } else if (direction == ItemTouchHelper.RIGHT) {
//                    // Right swipe => edit
//                    CardItem item = cardAdapter.getItem(pos);
//                    // Start EditCardActivity, or do it inline
//                    Intent intent = new Intent(getContext(), EditCardActivity.class);
//                    intent.putExtra("title", item.getTitle());
//                    intent.putExtra("description", item.getDescription());
//                    intent.putExtra("position", pos);
//                    startActivityForResult(intent, 101);
//                }
//            }
//
//            // For customizing swipe background (red bin, gray edit, etc.)
//            @Override
//            public void onChildDraw(@NonNull Canvas c, @NonNull RecyclerView recyclerView,
//                                    @NonNull RecyclerView.ViewHolder viewHolder,
//                                    float dX, float dY, int actionState, boolean isCurrentlyActive) {
//                super.onChildDraw(c, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive);
//                // Here you can draw backgrounds/icons if you want fancy UI (e.g. red behind left swipe, etc.)
//            }
//
//            // Only allow reorder if in edit mode
//            @Override
//            public int getMovementFlags(@NonNull RecyclerView recyclerView,
//                                        @NonNull RecyclerView.ViewHolder viewHolder) {
//                int dragFlags = cardAdapter.isEditMode() ?
//                        (ItemTouchHelper.UP | ItemTouchHelper.DOWN) : 0;
//                int swipeFlags = ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT;
//                return makeMovementFlags(dragFlags, swipeFlags);
//            }
//        };
//
//        new ItemTouchHelper(swipeCallback).attachToRecyclerView(recyclerView);
//    }
//
//
//    private void attachSwipeAndDragHelper() {
//        ItemTouchHelper.SimpleCallback callback = new ItemTouchHelper.SimpleCallback(
//                // Drag flags (up/down) only in edit mode
//                ItemTouchHelper.UP | ItemTouchHelper.DOWN,
//                // Swipe left or right for normal mode
//                ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT
//        ) {
//            @Override
//            public boolean onMove(@NonNull RecyclerView recyclerView,
//                                  @NonNull RecyclerView.ViewHolder viewHolder,
//                                  @NonNull RecyclerView.ViewHolder target) {
//                if (isEditMode) {
//                    int from = viewHolder.getAdapterPosition();
//                    int to = target.getAdapterPosition();
//                    cardAdapter.swapItems(from, to);
//                    return true;
//                }
//                return false;
//            }
//
//            @Override
//            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
//                int pos = viewHolder.getAdapterPosition();
//                CardItem item = cardAdapter.getItem(pos);
//
//                if (!isEditMode) {
//                    // Normal mode swipes
//                    if (direction == ItemTouchHelper.LEFT) {
//                        // Left => Delete
//                        cardAdapter.removeItem(pos);
//                    } else if (direction == ItemTouchHelper.RIGHT) {
//                        // Right => Edit
//                        Intent intent = new Intent(getContext(), EditCardActivity.class);
//                        intent.putExtra("title", item.getTitle());
//                        intent.putExtra("description", item.getDescription());
//                        intent.putExtra("position", pos);
//                        startActivityForResult(intent, 101);
//                    }
//                } else {
//                    // In edit mode, maybe we do nothing if user swipes
//                    // Revert the swipe
//                    cardAdapter.notifyItemChanged(pos);
//                }
//            }
//
//            @Override
//            public void onChildDraw(@NonNull Canvas c, @NonNull RecyclerView recyclerView,
//                                    @NonNull RecyclerView.ViewHolder viewHolder,
//                                    float dX, float dY,
//                                    int actionState, boolean isCurrentlyActive) {
//                if (actionState == ItemTouchHelper.ACTION_STATE_SWIPE && !isEditMode) {
//                    // Show background color + icon for left or right swipe
//                    drawSwipeBackground(c, viewHolder, dX);
//                }
//                super.onChildDraw(c, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive);
//            }
//
//            @Override
//            public int getMovementFlags(@NonNull RecyclerView recyclerView,
//                                        @NonNull RecyclerView.ViewHolder viewHolder) {
//                // If in edit mode, allow up/down drag; if not, no drag
//                int dragFlags = isEditMode ? (ItemTouchHelper.UP | ItemTouchHelper.DOWN) : 0;
//                // Always allow left/right swipe in normal mode
//                int swipeFlags = !isEditMode ? (ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT) : 0;
//                return makeMovementFlags(dragFlags, swipeFlags);
//            }
//        };
//
//        new ItemTouchHelper(callback).attachToRecyclerView(recyclerView);
//    }
//
//    private void drawSwipeBackground(@NonNull Canvas c,
//                                     @NonNull RecyclerView.ViewHolder viewHolder,
//                                     float dX) {
//        // This is a typical approach to show a colored background + icon while swiping.
//        // For brevity, we’ll show a simplified version:
//
//        View itemView = viewHolder.itemView;
//        Paint paint = new Paint();
//        Bitmap icon;
//
//        if (dX > 0) {
//            // Swiping to the right => Gray background for "edit"
//            paint.setColor(Color.LTGRAY);
//            // your edit icon
//            icon = BitmapFactory.decodeResource(getResources(), R.drawable.baseline_edit_24);
//
//        } else {
//            // Swiping to the left => Red background for "delete"
//            paint.setColor(Color.RED);
//            // your delete icon
//            icon = BitmapFactory.decodeResource(getResources(), R.drawable.baseline_delete_forever_24);
//        }
//
//        // Draw background
//        RectF background = new RectF(itemView.getLeft(), itemView.getTop(),
//                itemView.getRight(), itemView.getBottom());
//        c.drawRect(background, paint);
//
//        // Draw icon (centered vertically, near left or right)
//        float iconSize = 48; // or icon.getWidth() if you want exact
//        float iconMargin = 32;
//        float top = itemView.getTop() + (itemView.getHeight() - iconSize) / 2f;
//        float bottom = top + iconSize;
//
//        if (dX > 0) {
//            float left = itemView.getLeft() + iconMargin;
//            float right = left + iconSize;
//            RectF iconDest = new RectF(left, top, right, bottom);
//            c.drawBitmap(icon, null, iconDest, paint);
//        } else {
//            float right = itemView.getRight() - iconMargin;
//            float left = right - iconSize;
//            RectF iconDest = new RectF(left, top, right, bottom);
//            c.drawBitmap(icon, null, iconDest, paint);
//        }
//    }
//
//
//
//    // Handle results from Add/Edit activities
//    @Override
//    public void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
//        super.onActivityResult(requestCode, resultCode, data);
//        if (resultCode == Activity.RESULT_OK && data != null) {
//            if (requestCode == 100) {
//                // AddCardActivity result
//                String newTitle = data.getStringExtra("title");
//                String newDesc = data.getStringExtra("description");
//                cardList.add(new CardItem(newTitle, newDesc));
//                cardAdapter.notifyItemInserted(cardList.size() - 1);
//            } else if (requestCode == 101) {
//                // EditCardActivity result
//                int position = data.getIntExtra("position", -1);
//                String editedTitle = data.getStringExtra("title");
//                String editedDesc = data.getStringExtra("description");
//
//                if (position >= 0 && position < cardList.size()) {
//                    cardList.get(position).setTitle(editedTitle);
//                    cardList.get(position).setDescription(editedDesc);
//                    cardAdapter.notifyItemChanged(position);
//                }
//            }
//        }
//    }
//
//    // Called when a card is clicked in normal mode
//    @Override
//    public void onCardClick(int position) {
//        if (cardAdapter.isEditMode()) {
//            // Toggle selected state
//            CardItem item = cardList.get(position);
//            item.setSelected(!item.isSelected());
//            cardAdapter.notifyItemChanged(position);
//        } else {
//            // opens the session of the card
//            Toast.makeText(getContext(), "Clicked " + cardList.get(position).getTitle(),
//                    Toast.LENGTH_SHORT).show();
//        }
//    }
//
//    // Called when a card is long-pressed
//    @Override
//    public void onCardLongClick(int position) {
//        if (!isEditMode) {
//            // Enter edit mode, select this card automatically
//            toggleEditMode();
//            CardItem item = cardList.get(position);
//            item.setSelected(true);
//            cardAdapter.notifyItemChanged(position);
//        }
//    }
//    @Override
//    public void onEditClick(int position) {
//        // from the edit icon in edit mode
//        CardItem item = cardList.get(position);
//        Intent intent = new Intent(getContext(), EditCardActivity.class);
//        intent.putExtra("title", item.getTitle());
//        intent.putExtra("description", item.getDescription());
//        intent.putExtra("position", position);
//        startActivityForResult(intent, 101);
//    }
//
//    private void confirmDeleteSelectedCards() {
//        if (!cardAdapter.hasSelectedItems()) {
//            Toast.makeText(getContext(), "No cards selected", Toast.LENGTH_SHORT).show();
//            return;
//        }
//        new AlertDialog.Builder(getContext())
//                .setTitle("Delete Selected")
//                .setMessage("Are you sure you want to delete the selected cards?")
//                .setPositiveButton("Delete", (dialog, which) -> {
//                    cardAdapter.removeSelectedItems();
//                    // exit edit mode after deletion
//                    toggleEditMode();
//                })
//                .setNegativeButton("Cancel", null)
//                .show();
//    }
//
//    @Override
//    public void onDeleteClick(int position) {
//        new AlertDialog.Builder(getContext())
//                .setTitle("Delete Selected")
//                .setMessage("Are you sure you want to delete?")
//                .setPositiveButton("Delete", (dialog, which) -> {
//                    cardAdapter.removeItem(position);
//                    // exit edit mode after deletion
//                    toggleEditMode();
//                })
//                .setNegativeButton("Cancel", null)
//                .show();
//
//    }
//
//    public void toggleEditMode() {
//        isEditMode = !isEditMode;
//        cardAdapter.setEditMode(isEditMode);
//        // Force re-draw menu
//        requireActivity().invalidateOptionsMenu();
//    }
//
//    // If user presses BACK while in edit mode, exit instead of leaving fragment
//    @Override
//    public void onResume() {
//        super.onResume();
//        requireActivity().getOnBackPressedDispatcher().addCallback(
//                getViewLifecycleOwner(),
//                new OnBackPressedCallback(true) {
//                    @Override
//                    public void handleOnBackPressed() {
//                        if (isEditMode) {
//                            toggleEditMode();
//                        } else {
//                            setEnabled(false);
//                            requireActivity().onBackPressed();
//                        }
//                    }
//                }
//        );
//    }
//}
