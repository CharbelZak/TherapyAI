//package com.example.therapyai.ui.fragments.worker;
//
//import android.os.Bundle;
//import android.text.Editable;
//import android.text.TextWatcher;
//import android.view.LayoutInflater;
//import android.view.View;
//import android.view.ViewGroup;
//import android.widget.EditText;
//
//import androidx.fragment.app.Fragment;
//import androidx.recyclerview.widget.LinearLayoutManager;
//import androidx.recyclerview.widget.RecyclerView;
//
//import com.example.therapyai.R;
//import com.example.therapyai.data.MockData;
//import com.example.therapyai.ui.search.SearchAdapter;
//
//import java.util.List;
//
//public class WorkerSearchFragment extends Fragment {
//
//    private EditText etSearch;
//    private RecyclerView rvSearchResults;
//    private SearchAdapter searchAdapter;
//
//    public WorkerSearchFragment() {
//        // Required empty public constructor
//    }
//
//    @Override
//    public View onCreateView(LayoutInflater inflater, ViewGroup container,
//                             Bundle savedInstanceState) {
//        View root = inflater.inflate(R.layout.fragment_therapist_data, container, false);
//
//        etSearch = root.findViewById(R.id.etSearch);
//        rvSearchResults = root.findViewById(R.id.rvSearchResults);
//
//        rvSearchResults.setLayoutManager(new LinearLayoutManager(getContext()));
//        searchAdapter = new SearchAdapter(getContext());
//        rvSearchResults.setAdapter(searchAdapter);
//
//        // Listen for text changes to do a "live" search
//        etSearch.addTextChangedListener(new TextWatcher() {
//            @Override
//            public void beforeTextChanged(CharSequence charSequence, int i, int i1, int i2) { }
//            @Override
//            public void onTextChanged(CharSequence charSequence, int i, int i1, int i2) {
//                performSearch(charSequence.toString());
//            }
//            @Override
//            public void afterTextChanged(Editable editable) { }
//        });
//
//        // Optionally, load all results initially or keep it empty
//        performSearch("");
//
//        return root;
//    }
//
//    private void performSearch(String query) {
//        List<Object> results = MockData.getInstance().searchAll(query);
//        searchAdapter.setResults(results);
//    }
//}
//
