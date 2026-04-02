package com.example.randomname;

import android.content.Context;
import android.content.SharedPreferences;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.util.*;

public class LotteryEngine {

    private static final String PREFS_NAME = "lottery_stats";
    private static final String KEY_STATS = "stats_counts";
    private static final String KEY_TOTAL = "total_picks";
    private static final String KEY_SELECTED = "selected_set";
    private static final String KEY_MODE = "current_mode";

    private final Context context;
    private final int[] weights = new int[24];
    private final String[] names = {
            "魏晨洋", "张宸奕", "虞呈鑫", "张仕阳", "汤李微", "徐峻阳", "李明扬", "张健栋",
            "孙凌枫", "王瑞可", "豆健锐", "蔡昕宸", "薛铭漾", "张泽明", "李嘉煜", "王  睿",
            "卞思懿", "陈宇曦", "任一帆", "陆佳程", "闵钮杰", "尤琪薇", "戚天乐", "李衍筱"
    };

    private int[] statsCounts;
    private int totalPicks;
    private Set<Integer> selectedSet;
    private String currentMode;
    private int currentNumber;

    public LotteryEngine(Context context) {
        this.context = context;
        Arrays.fill(weights, 1);
        loadData();
        currentNumber = getNextRandomNumber();
        if (currentNumber == -1) currentNumber = 1;
    }

    private void loadData() {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        totalPicks = prefs.getInt(KEY_TOTAL, 0);
        String statsJson = prefs.getString(KEY_STATS, null);
        if (statsJson != null) {
            Type type = new TypeToken<int[]>(){}.getType();
            statsCounts = new Gson().fromJson(statsJson, type);
        } else {
            statsCounts = new int[24];
        }
        String setJson = prefs.getString(KEY_SELECTED, null);
        if (setJson != null) {
            Type type = new TypeToken<Set<Integer>>(){}.getType();
            selectedSet = new Gson().fromJson(setJson, type);
        } else {
            selectedSet = new HashSet<>();
        }
        currentMode = prefs.getString(KEY_MODE, "repeat");
    }

    private void saveData() {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();
        editor.putInt(KEY_TOTAL, totalPicks);
        editor.putString(KEY_STATS, new Gson().toJson(statsCounts));
        editor.putString(KEY_SELECTED, new Gson().toJson(selectedSet));
        editor.putString(KEY_MODE, currentMode);
        editor.apply();
    }

    private int getWeightedRandomFromList(List<Integer> candidates) {
        if (candidates.isEmpty()) return -1;
        int total = 0;
        for (int num : candidates) total += weights[num - 1];
        if (total <= 0) return candidates.get((int)(Math.random() * candidates.size()));
        double rand = Math.random() * total;
        double acc = 0;
        for (int num : candidates) {
            acc += weights[num - 1];
            if (rand < acc) return num;
        }
        return candidates.get(candidates.size() - 1);
    }

    public int getNextRandomNumber() {
        if ("repeat".equals(currentMode)) {
            int total = 0;
            for (int w : weights) total += w;
            if (total <= 0) return (int)(Math.random() * 24) + 1;
            double rand = Math.random() * total;
            double acc = 0;
            for (int i = 0; i < 24; i++) {
                acc += weights[i];
                if (rand < acc) return i + 1;
            }
            return 24;
        } else {
            List<Integer> remaining = new ArrayList<>();
            for (int i = 1; i <= 24; i++) {
                if (!selectedSet.contains(i)) remaining.add(i);
            }
            if (remaining.isEmpty()) return -1;
            return getWeightedRandomFromList(remaining);
        }
    }

    public void recordCurrentPick() {
        if (currentNumber < 1 || currentNumber > 24) return;
        statsCounts[currentNumber - 1]++;
        totalPicks++;
        if ("unique".equals(currentMode)) {
            selectedSet.add(currentNumber);
        }
        saveData();
    }

    public void reset(String newMode) {
        currentMode = newMode;
        statsCounts = new int[24];
        totalPicks = 0;
        selectedSet.clear();
        currentNumber = getNextRandomNumber();
        if (currentNumber == -1) currentNumber = 1;
        saveData();
    }

    public int generateNextNumber() {
        int next = getNextRandomNumber();
        if (next != -1) {
            currentNumber = next;
        }
        return currentNumber;
    }

    public String getCurrentMode() {
        return currentMode;
    }

    public int getCurrentNumber() {
        return currentNumber;
    }

    public String getStatsJson() {
        Map<String, Object> stats = new HashMap<>();
        stats.put("total", totalPicks);
        List<Map<String, Object>> list = new ArrayList<>();
        for (int i = 0; i < 24; i++) {
            Map<String, Object> item = new HashMap<>();
            item.put("number", i + 1);
            item.put("name", names[i]);
            item.put("count", statsCounts[i]);
            double prob = totalPicks == 0 ? 0 : (statsCounts[i] * 100.0 / totalPicks);
            item.put("probability", prob);
            list.add(item);
        }
        stats.put("data", list);
        return new Gson().toJson(stats);
    }

    public int getRemainingCount() {
        if ("unique".equals(currentMode)) {
            return 24 - selectedSet.size();
        }
        return 24;
    }

    public String getName(int number) {
        if (number >= 1 && number <= 24) return names[number - 1];
        return "?";
    }
}