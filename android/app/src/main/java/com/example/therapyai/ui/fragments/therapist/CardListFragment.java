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
