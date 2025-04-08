//package com.example.therapyai.ui.adapters;
//
//
//import android.content.Context;
//import android.view.LayoutInflater;
//import android.view.View;
//import android.view.ViewGroup;
//import android.widget.TextView;
//
//import androidx.annotation.NonNull;
//import androidx.recyclerview.widget.RecyclerView;
//
//import com.example.therapyai.R;
//import com.example.therapyai.data.local.models.DataEntry;
//
//import java.util.ArrayList;
//import java.util.List;
//
//
//public class DataEntryAdapter extends RecyclerView.Adapter<DataEntryAdapter.DataViewHolder> {
//    private List<DataEntry> dataEntryItems;
//    private List<DataEntry> allDataEntryItems;
//    private Context context;
//    private OnEntryInteractionListener listener;
//
//    public interface OnEntryInteractionListener {
//        void onDataEntryClick(int position);
//    }
//
//
//    public DataEntryAdapter(Context context, OnEntryInteractionListener listener) {
//        this.context = context;
//        this.dataEntryItems = new ArrayList<>();
//        this.allDataEntryItems = new ArrayList<>();
//        this.listener = listener;
//
//    }
//
//    @NonNull
//    @Override
//    public DataViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
//        View view = LayoutInflater.from(parent.getContext())
//                .inflate(R.layout.item_data_search, parent, false);
//        return new DataViewHolder(view);
//    }
//
//    @Override
//    public void onBindViewHolder(@NonNull DataViewHolder holder, int position) {
//        DataEntry item = dataEntryItems.get(position);
//        holder.tvSessionName.setText(item.getSessionType());
//        holder.tvSessionDate.setText(item.getDate());
//        holder.tvEntryName.setText(item.getName());
//        holder.tvEntryId.setText(item.getId());
//
//        holder.itemView.setOnClickListener(v -> {
//            if (listener != null) {
//                listener.onDataEntryClick(position);
//            }
//        });
//
//    }
//
//    @Override
//    public int getItemCount() {
//        return dataEntryItems.size();
//    }
//
//    public void setDataEntries(List<DataEntry> cardItems) {
//        this.dataEntryItems = cardItems;
//        this.allDataEntryItems = new ArrayList<>(cardItems);
//        notifyDataSetChanged();
//    }
//
//    public List<DataEntry> getDataEntries() {
//        return dataEntryItems;
//    }
//
//
//    static class DataViewHolder extends RecyclerView.ViewHolder {
//        TextView tvSessionName;
//        TextView tvSessionDate;
//        TextView tvEntryName;
//        TextView tvEntryId;
//        TextView tvField1;
//        TextView tvField2;
//
//
//        public DataViewHolder(@NonNull View itemView) {
//            super(itemView);
//            tvSessionName = itemView.findViewById(R.id.tvSessionName);
//            tvSessionDate = itemView.findViewById(R.id.tvSessionDate);
//            tvEntryName = itemView.findViewById(R.id.tvEntryName);
//            tvEntryId = itemView.findViewById(R.id.tvEntryId);
//            tvField1 = itemView.findViewById(R.id.tvField1);
//            tvField2 = itemView.findViewById(R.id.tvField2);
//
//
//        }
//    }
//}
