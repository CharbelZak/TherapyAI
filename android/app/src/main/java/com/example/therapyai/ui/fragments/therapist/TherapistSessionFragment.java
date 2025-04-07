package com.example.therapyai.ui.fragments.therapist;

import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.util.Log;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.SearchView;
import androidx.core.content.ContextCompat;
import androidx.core.view.MenuHost;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.therapyai.R;
import com.example.therapyai.TherapyAIApp;
import com.example.therapyai.data.local.db.AppDatabase;
import com.example.therapyai.data.local.models.CardItem;
import com.example.therapyai.data.local.models.CategoryItem;
import com.example.therapyai.ui.adapters.CategoryAdapter;
import com.example.therapyai.ui.adapters.SessionCardAdapter;
import com.example.therapyai.ui.sessions.FormActivity;
import com.google.android.material.floatingactionbutton.FloatingActionButton;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;


public class TherapistSessionFragment extends Fragment implements SessionCardAdapter.OnCardInteractionListener, CategoryAdapter.OnCategoryInteractionListener {
    private AppDatabase db;
    private RecyclerView cardRecyclerView;

    private SessionCardAdapter sessionCardAdapter;
    private boolean isEditMode = false;
    private ItemTouchHelper itemTouchHelper;
    private FloatingActionButton fabAdd;
    private RecyclerView recyclerViewCategories;
    private CategoryAdapter categoryAdapter;
    private List<CategoryItem> categoryItemList = new ArrayList<>();

    private boolean isSearchActive = false;
    private String currentSearchQuery = "";
    private String selectedCategory = "All"; // by default
    private CategoryItem allCategoryItem;
    private CategoryItem addCategoryItem;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_therapist_session, container, false);
        Log.d("TherapistSessionFragment", "onCreateView: ");
        db = TherapyAIApp.getInstance().getDb();

        setupCardRecyclerView(view);
        setupCategoryRecyclerView(view);
        setupMenuProvider();
        setupBackPressHandler();


        fabAdd = view.findViewById(R.id.fabAddCard);
        fabAdd.setOnClickListener(v -> {
            Intent intent = new Intent(requireContext(), AddCardActivity.class);
            startActivity(intent);
        });

        return view;
    }

//    @Override
//    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
//        super.onViewCreated(view, savedInstanceState);
//
//        // After the view is created, we can refresh the category row
//        refreshCategoryButtons();
//    }

    private void setupCardRecyclerView(View view) {
        cardRecyclerView = view.findViewById(R.id.cardRecyclerView);
        cardRecyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));

        // Create adapter with the interaction listener
        sessionCardAdapter = new SessionCardAdapter(requireContext(), this);
        cardRecyclerView.setAdapter(sessionCardAdapter);

        // Remove default padding/margin
        cardRecyclerView.setPadding(0, 0, 0, 0);
        cardRecyclerView.setClipToPadding(true);

        // Add divider decoration
        cardRecyclerView.addItemDecoration(new CardDividerDecoration(requireContext()));

        // Setup both swipe and drag functionality
        setupItemTouchHelper();


        // Load cards from database instead of adding test items
        List<CardItem> savedCards = db.cardDao().getAllCards();
        if (savedCards != null && !savedCards.isEmpty()) {
            for (CardItem card : savedCards) {
                sessionCardAdapter.addItem(card);
            }
        } else {
            // Add default cards only if none exist
            sessionCardAdapter.addItem(new CardItem("Default - Dialog", "Regular dialog", "All"));
            sessionCardAdapter.addItem(new CardItem("Recreation - Dialog", "Dialog with special focus", "All"));
            sessionCardAdapter.addItem(new CardItem("VR", "Description 3", "All"));
            sessionCardAdapter.addItem(new CardItem("Relax Session - Name", "Description 4", "All"));

            // Save these default cards to the database
            for (CardItem card : sessionCardAdapter.getAllItems()) {
                db.cardDao().insertCard(card);
            }
        }
    }

//    private void setupCategoryRecyclerView(View view) {
//        recyclerViewCategories = view.findViewById(R.id.categoryRecyclerView);
//        recyclerViewCategories.setLayoutManager(
//                new LinearLayoutManager(requireContext(),
//                        LinearLayoutManager.HORIZONTAL,
//                        false));
//
//        categoryAdapter = new CategoryAdapter(requireContext(), this);
//        recyclerViewCategories.setAdapter(categoryAdapter);
//
//        categoryItemList = db.categoryDao().getNonDefaultCategories();
//
//        allCategoryItem = db.categoryDao().getDefaultAllCategory();
//        allCategoryItem.setSelected(true);
//
//        addCategoryItem = db.categoryDao().getDefaultAddCategory();
//
//
//        categoryItemList.add(0, allCategoryItem);
//        categoryItemList.add(addCategoryItem);
//
//
////        // test items
////        categoryItemList.add(new CategoryItem("Dialog"));
////        categoryItemList.add(new CategoryItem("VR"));
////        categoryItemList.add(new CategoryItem("Special"));
//
//        Log.d("CategoryItemList", "allCategoryItem: " + allCategoryItem.getName());
//        Log.d("CategoryItemList", "addCategoryItem: " + addCategoryItem.getName());
//        Log.d("CategoryItemList", "categoryItemList: " + categoryItemList.toString());
//
//        categoryAdapter.setCategories(categoryItemList);
//    }

    private void setupCategoryRecyclerView(View view) {
        recyclerViewCategories = view.findViewById(R.id.categoryRecyclerView);
        recyclerViewCategories.setLayoutManager(
                new LinearLayoutManager(requireContext(),
                        LinearLayoutManager.HORIZONTAL,
                        false));

        categoryAdapter = new CategoryAdapter(requireContext(), this);
        recyclerViewCategories.setAdapter(categoryAdapter);

        // Get categories from database
        categoryItemList = new ArrayList<>();

        // First add the default "All" category which should always be first
        allCategoryItem = db.categoryDao().getDefaultAllCategory();
        if (allCategoryItem == null) {
            // Create it if it doesn't exist
            allCategoryItem = new CategoryItem("All");
            allCategoryItem.setSelected(true);
            db.categoryDao().insertCategory(allCategoryItem);
        } else {
            allCategoryItem.setSelected(true);
        }
        categoryItemList.add(allCategoryItem);

        // Then add all user-created categories
        List<CategoryItem> userCategories = db.categoryDao().getNonDefaultCategories();
        if (userCategories != null) {
            categoryItemList.addAll(userCategories);
        }

        // Always add the "+" category at the end
        addCategoryItem = db.categoryDao().getDefaultAddCategory();
        if (addCategoryItem == null) {
            // Create it if it doesn't exist
            addCategoryItem = new CategoryItem("+");
            db.categoryDao().insertCategory(addCategoryItem);
        }
        categoryItemList.add(addCategoryItem);

        categoryAdapter.setCategories(categoryItemList);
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
                    sessionCardAdapter.swapItems(fromPos, toPos);
                    return true;
                }
                return false;
            }

//            @Override
//            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
//                int position = viewHolder.getAdapterPosition();
//
//                // Only allow swipe actions in non-edit mode
//                if (!isEditMode) {
//                    if (direction == ItemTouchHelper.LEFT) {
//                        // Show delete confirmation
//                        showDeleteDialog(position);
//                    } else if (direction == ItemTouchHelper.RIGHT) {
//                        // Archive action
//                        editItem(position);
//                    }
//                } else {
//                    // Reset the swipe if in edit mode
//                    cardAdapter.notifyItemChanged(position);
//                }
//
//            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
                int position = viewHolder.getAdapterPosition();

                // Only allow swipe actions in non-edit mode
                if (!isEditMode) {
                    if (direction == ItemTouchHelper.LEFT) {
                        // Show delete confirmation
                        showDeleteDialog(position);
                        // Reset the swiped item if not deleted within the dialog
                        sessionCardAdapter.notifyItemChanged(position);
                    } else if (direction == ItemTouchHelper.RIGHT) {
                        // Archive action or edit action
                        editItem(position);
                        // Reset the swiped item immediately after starting the edit activity
                        sessionCardAdapter.notifyItemChanged(position);
                    }
                } else {
                    // Reset the swipe if in edit mode
                    sessionCardAdapter.notifyItemChanged(position);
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
        itemTouchHelper.attachToRecyclerView(cardRecyclerView);
    }



    private void setupMenuProvider() {
        MenuHost menuHost = requireActivity();
        menuHost.addMenuProvider(new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
                menuInflater.inflate(R.menu.menu_session_fragment, menu);

                final Menu finalMenu = menu;

                MenuItem searchItem = menu.findItem(R.id.action_search);
                SearchView searchView = (SearchView) searchItem.getActionView();

                // Optional: Customize SearchView hints, icons, etc.
                searchView.setQueryHint("Search cards...");

                searchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
                    @Override
                    public boolean onQueryTextSubmit(String query) {
                        sessionCardAdapter.filter(query);
                        return false;
                    }

                    @Override
                    public boolean onQueryTextChange(String newText) {
                        sessionCardAdapter.filter(newText);
                        return false;
                    }
                });

                // Listen for expand/collapse
                searchItem.setOnActionExpandListener(new MenuItem.OnActionExpandListener() {
                    @Override
                    public boolean onMenuItemActionExpand(MenuItem item) {
                        finalMenu.findItem(R.id.action_edit_cards).setVisible(false);
                        finalMenu.findItem(R.id.action_delete).setVisible(false);
                        return true; // return true to allow expansion
                    }

                    @Override
                    public boolean onMenuItemActionCollapse(MenuItem item) {
                        finalMenu.findItem(R.id.action_edit_cards).setVisible(true);
                        finalMenu.findItem(R.id.action_delete).setVisible(isEditMode);
                        // Clear the search filter if you want
                        sessionCardAdapter.filter("");
                        return true; // return true to allow collapse
                    }
                });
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

//            @Override
//            public void onPrepareMenu(@NonNull Menu menu) {
//                MenuItem editItem = menu.findItem(R.id.action_edit_cards);
//                MenuItem deleteItem = menu.findItem(R.id.action_delete);
//
//
//                editItem.setIcon(isEditMode ?
//                        R.drawable.baseline_done_all_24 :
//                        R.drawable.baseline_edit_24);
//                deleteItem.setVisible(isEditMode);
//
//            }
            @Override
            public void onPrepareMenu(@NonNull Menu menu) {
                MenuItem editItem = menu.findItem(R.id.action_edit_cards);
                MenuItem deleteItem = menu.findItem(R.id.action_delete);
                MenuItem searchItem = menu.findItem(R.id.action_search);

                // Update icons based on edit mode
                editItem.setIcon(isEditMode ?
                        R.drawable.baseline_done_all_24 :
                        R.drawable.baseline_edit_24);
                deleteItem.setVisible(isEditMode);
//                editItem.setVisible(!isSearchActive);

                // Manage search item visibility and collapse if needed
                if (isEditMode) {
                    // Collapse the search view if expanded and hide search
                    if (searchItem.isActionViewExpanded()) {
                        searchItem.collapseActionView();
                    }
                    searchItem.setVisible(false);
                } else {
                    searchItem.setVisible(true);
                }


                // Tint icons based on a theme attribute
                int tintColor = getThemeColor(R.attr.colorOnPrimaryBackground);
                if (editItem.getIcon() != null) {
                    editItem.getIcon().setTint(tintColor);
                }
                if (deleteItem.getIcon() != null) {
                    deleteItem.getIcon().setTint(tintColor);
                }
                if (searchItem.getIcon() != null) {
                    searchItem.getIcon().setTint(tintColor);
                }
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
        sessionCardAdapter.setEditMode(isEditMode);
        selectedCategory = isEditMode ? "All" : selectedCategory;
        requireActivity().invalidateOptionsMenu();
    }

    private void showDeleteDialog(int position) {
        new AlertDialog.Builder(requireContext())
                .setTitle("Delete Item")
                .setMessage("Are you sure you want to delete this item?")
                .setPositiveButton("Delete", (dialog, which) -> {
                    sessionCardAdapter.removeItem(position);
                })
                .setNegativeButton("Cancel", (dialog, which) -> {
                    sessionCardAdapter.notifyItemChanged(position);
                })
                .show();
    }

    private void editItem(int position) {
        CardItem item = sessionCardAdapter.getItem(position);
        if (item == null) return;

        // Launch an EditActivity and pass the card info
        Intent intent = new Intent(requireContext(), EditCardActivity.class);
        intent.putExtra(EditCardActivity.EXTRA_TITLE, item.getTitle());
        intent.putExtra(EditCardActivity.EXTRA_DESCRIPTION, item.getDescription());
        startActivity(intent);


        Toast.makeText(requireContext(), "Opening EditActivity ...", Toast.LENGTH_SHORT).show();
    }

    private void deleteSelectedItems() {
        if (!sessionCardAdapter.hasSelectedItems()) {
            Toast.makeText(requireContext(), "No items selected", Toast.LENGTH_SHORT).show();
            return;
        }

        new AlertDialog.Builder(requireContext())
                .setTitle("Delete Selected")
                .setMessage("Are you sure you want to delete the selected items?")
                .setPositiveButton("Delete", (dialog, which) -> {
                    sessionCardAdapter.removeSelectedItems();
                    toggleEditMode();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // OnCardInteractionListener implementation
    @Override
    public void onCardClick(int position) {
        if (isEditMode) {
            sessionCardAdapter.toggleSelection(position);
        } else {
            // Opens activity based on card
            CardItem item = sessionCardAdapter.getItem(position);
            if (item == null) {
                Toast.makeText(requireContext(), "Clicked Item does not exist, Please reload app",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            // TODO: open relevant activity based on card with solid logic, for now opens
            //       default which is to record audio sesh

            Intent intent = new Intent(requireContext(), FormActivity.class);
            intent.putExtra(FormActivity.EXTRA_TITLE, item.getTitle());
            intent.putExtra(FormActivity.EXTRA_DESCRIPTION, item.getDescription());
            startActivity(intent);
        }
    }

    @Override
    public void onCardLongClick(int position) {
        if (!isEditMode) {
            toggleEditMode();
            sessionCardAdapter.selectItem(position);
        }
    }

    @Override
    public void onDeleteClick(int position) {
        showDeleteDialog(position);
    }

    @Override
    public void onEditClick(int position) {
        // Implement edit action
        CardItem item = sessionCardAdapter.getItem(position);
        if (item != null) {
            Toast.makeText(requireContext(), "Edit: " + item.getTitle(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onDragHandle(RecyclerView.ViewHolder viewHolder) {
        if (isEditMode) {
            // Start drag using ItemTouchHelper instead of native drag-and-drop
            itemTouchHelper.startDrag(viewHolder);
        }
    }

    private void filterCards() {
        if (isSearchActive && !currentSearchQuery.isEmpty()) {
            // Filter among ALL cards by the search query
            sessionCardAdapter.filter(currentSearchQuery);
        } else {
            // Search not active. Filter by selectedCategory (unless it's "All")
            if ("All".equalsIgnoreCase(selectedCategory)) {
                sessionCardAdapter.filterCategory(null);
                // or pass "ALL" to show everything
            } else {
                sessionCardAdapter.filterCategory(selectedCategory);
            }
        }
    }

    @Override
    public void onCategorySelected(String categoryName) { // probably can be optimized
        if (isEditMode){
            return;
        }
        if (!Objects.equals(categoryName, "+")) {
            // Mark this category as selected, unselect others, unselect if already selected
            boolean selectedFlag = false;
            for (CategoryItem cat : categoryItemList) {
                if (cat.getName().equalsIgnoreCase(categoryName)) {
                    selectedFlag = cat.isSelected();
                    cat.setSelected(!selectedFlag);
                }
                else {
                    cat.setSelected(cat.getName().equals(categoryName));
                }
            }
            if (!categoryName.equalsIgnoreCase("All")) {
                allCategoryItem.setSelected(selectedFlag);
            }

            categoryAdapter.notifyDataSetChanged();

            // Update the currently selected category

            selectedCategory = !selectedFlag ? categoryName : "All";

            // Apply the filter logic
            isSearchActive = false;         // or keep it active if you want combined logic
            currentSearchQuery = "";        // clear search
            filterCards();
        }
        else{
            showAddCategoryDialog();
        }
    }

    @Override
    public void onCategoryLongPressed(String categoryName, int position) {
        // Show an edit/delete dialog
        showEditDeleteCategoryDialog(categoryName, position);
    }

//    private void showEditDeleteCategoryDialog(String categoryName, int position) {
//        new AlertDialog.Builder(requireContext())
//                .setTitle("Edit/Delete Category")
//                .setItems(new String[]{"Edit", "Delete"}, (dialog, which) -> {
//                    switch (which) {
//                        case 0: // Edit
//                            showEditCategoryDialog(categoryName, position);
//                            break;
//                        case 1: // Delete
//                            // If it's "All", maybe disallow
//                            if ("All".equalsIgnoreCase(categoryName) || "+".equalsIgnoreCase(categoryName)) {
//                                Toast.makeText(requireContext(),
//                                        "Cannot delete 'All' category",
//                                        Toast.LENGTH_SHORT).show();
//                                return;
//                            }
//                            categoryItemList.remove(position);
//                            categoryAdapter.setCategories(categoryItemList);
//
//                            // If user removed the selected category,
//                            // fall back to "All"
//                            if (selectedCategory.equalsIgnoreCase(categoryName)) {
//                                selectedCategory = "All";
//                                selectCategoryByName("All");
//                            }
//                            break;
//                    }
//                })
//                .setNegativeButton("Cancel", null)
//                .show();
//    }

    private void showEditDeleteCategoryDialog(String categoryName, int position) {
        // Don't allow operations on system categories
        if ("All".equalsIgnoreCase(categoryName) || "+".equalsIgnoreCase(categoryName)) {
            Toast.makeText(requireContext(),
                    "Cannot modify system categories",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        new AlertDialog.Builder(requireContext())
                .setTitle("Edit/Delete Category")
                .setItems(new String[]{"Edit", "Delete"}, (dialog, which) -> {
                    switch (which) {
                        case 0: // Edit
                            showEditCategoryDialog(categoryName, position);
                            break;
                        case 1: // Delete
                            // Get the category from database
                            CategoryItem categoryToDelete = db.categoryDao().getCategoryByName(categoryName);
                            if (categoryToDelete != null) {
                                // Show confirmation dialog with warning about cards
                                new AlertDialog.Builder(requireContext())
                                        .setTitle("Delete Category")
                                        .setMessage("This will move all cards in this category to 'All'. Continue?")
                                        .setPositiveButton("Delete", (innerDialog, innerWhich) -> {
                                            // Move all cards in this category to "All"
                                            List<CardItem> cardsToUpdate = db.cardDao().getCardsByCategory(categoryName);
                                            if (cardsToUpdate != null) {
                                                for (CardItem card : cardsToUpdate) {
                                                    card.setCategory("All");
                                                    db.cardDao().updateCard(card);
                                                }
                                            }

                                            // Delete from database
                                            db.categoryDao().deleteCategory(categoryToDelete);

                                            // Remove from UI list
                                            categoryItemList.remove(position);
                                            categoryAdapter.setCategories(categoryItemList);

                                            // If user removed the selected category,
                                            // fall back to "All"
                                            if (selectedCategory.equalsIgnoreCase(categoryName)) {
                                                selectedCategory = "All";
                                                selectCategoryByName("All");
                                            }

                                            // Refresh card display
                                            filterCards();
                                        })
                                        .setNegativeButton("Cancel", null)
                                        .show();
                            }
                            break;
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

//    private void showEditCategoryDialog(String oldName, int position) {
//        final EditText input = new EditText(requireContext());
//        input.setText(oldName);
//
//        new AlertDialog.Builder(requireContext())
//                .setTitle("Edit Category")
//                .setView(input)
//                .setPositiveButton("Save", (dialog, which) -> {
//                    String newName = input.getText().toString().trim();
//                    if (!newName.isEmpty()) {
//                        // rename in the list
//                        categoryItemList.get(position).setName(newName);
//
//                        // if it was selected, update selectedCategory
//                        if (selectedCategory.equalsIgnoreCase(oldName)) {
//                            selectedCategory = newName;
//                        }
//
//                        categoryAdapter.setCategories(categoryItemList);
//                    }
//                })
//                .setNegativeButton("Cancel", null)
//                .show();
//    }

    private void showEditCategoryDialog(String oldName, int position) {
        // Don't allow editing "All" or "+" categories
        if ("All".equalsIgnoreCase(oldName) || "+".equalsIgnoreCase(oldName)) {
            Toast.makeText(requireContext(),
                    "Cannot edit system categories",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        final EditText input = new EditText(requireContext());
        input.setText(oldName);

        new AlertDialog.Builder(requireContext())
                .setTitle("Edit Category")
                .setView(input)
                .setPositiveButton("Save", (dialog, which) -> {
                    String newName = input.getText().toString().trim();
                    if (!newName.isEmpty()) {
                        // Get the category from database
                        CategoryItem categoryToUpdate = db.categoryDao().getCategoryByName(oldName);
                        if (categoryToUpdate != null) {
                            // Update in database
                            categoryToUpdate.setName(newName);
                            db.categoryDao().updateCategory(categoryToUpdate);

                            // Update in the list
                            categoryItemList.get(position).setName(newName);

                            // If it was selected, update selectedCategory
                            if (selectedCategory.equalsIgnoreCase(oldName)) {
                                selectedCategory = newName;
                            }

                            // Also update all cards with this category
                            List<CardItem> cardsToUpdate = db.cardDao().getCardsByCategory(oldName);
                            if (cardsToUpdate != null) {
                                for (CardItem card : cardsToUpdate) {
                                    card.setCategory(newName);
                                    db.cardDao().updateCard(card);
                                }
                            }

                            categoryAdapter.setCategories(categoryItemList);
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void selectCategoryByName(String catName) {
        for (CategoryItem cat : categoryItemList) {
            cat.setSelected(cat.getName().equalsIgnoreCase(catName));
        }
        categoryAdapter.notifyDataSetChanged();
        filterCards();
    }

//    private void showAddCategoryDialog() {
//        final EditText input = new EditText(requireContext());
//        input.setHint("Category name");
//
//        new AlertDialog.Builder(requireContext())
//                .setTitle("Add Category")
//                .setView(input)
//                .setPositiveButton("Add", (dialog, which) -> {
//                    String newCat = input.getText().toString().trim();
//                    if (!newCat.isEmpty()) {
//                        // Check if category already exists
//                        boolean exists = false;
//                        for (CategoryItem cat : categoryItemList) {
//                            if (cat.getName().equalsIgnoreCase(newCat)) {
//                                exists = true;
//                                break;
//                            }
//                        }
//                        if (!exists) {
//                            categoryItemList.add(new CategoryItem(newCat));
//                            categoryAdapter.setCategories(categoryItemList);
//                        } else {
//                            Toast.makeText(requireContext(),
//                                    "Category already exists",
//                                    Toast.LENGTH_SHORT).show();
//                        }
//                    }
//                })
//                .setNegativeButton("Cancel", null)
//                .show();
//    }

    private void showAddCategoryDialog() {
        final EditText input = new EditText(requireContext());
        input.setHint("Category name");

        new AlertDialog.Builder(requireContext())
                .setTitle("Add Category")
                .setView(input)
                .setPositiveButton("Add", (dialog, which) -> {
                    String newCat = input.getText().toString().trim();
                    if (!newCat.isEmpty()) {
                        // Check if category already exists
                        boolean exists = false;
                        for (CategoryItem cat : categoryItemList) {
                            if (cat.getName().equalsIgnoreCase(newCat)) {
                                exists = true;
                                break;
                            }
                        }
                        if (!exists) {
                            CategoryItem newCategory = new CategoryItem(newCat);

                            // Insert into database
                            db.categoryDao().insertCategory(newCategory);

                            // Add to list before the "+" button
                            categoryItemList.add(categoryItemList.size() - 1, newCategory);
                            categoryAdapter.setCategories(categoryItemList);
                        } else {
                            Toast.makeText(requireContext(),
                                    "Category already exists",
                                    Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private int getThemeColor(int attr) {
        TypedValue typedValue = new TypedValue();
        requireContext().getTheme().resolveAttribute(attr, typedValue, true);
        return typedValue.data;
    }



}
