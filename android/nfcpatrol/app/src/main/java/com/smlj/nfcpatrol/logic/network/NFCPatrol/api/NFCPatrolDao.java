package com.smlj.nfcpatrol.logic.network.NFCPatrol.api;

import com.smlj.nfcpatrol.core.network.PageSerializable;
import com.smlj.nfcpatrol.core.network.http.RetrofitProvider;
import com.smlj.nfcpatrol.logic.network.NFCPatrol.LineInfo;
import com.smlj.nfcpatrol.logic.network.NFCPatrol.RecordInfo;
import com.smlj.nfcpatrol.logic.network.NFCPatrol.TNFCPatrolPoint;
import com.smlj.nfcpatrol.logic.network.NFCPatrol.TNFCPatrolPosition;

import java.util.ArrayList;

import retrofit2.Call;

public class NFCPatrolDao {
    private static final NFCPatrolAPIService api = RetrofitProvider.instance().create(NFCPatrolAPIService.class);

    private static NFCPatrolDao _instance;

    public static NFCPatrolDao instance() {
        if (_instance == null) {
            _instance = new NFCPatrolDao();
        }
        return _instance;
    }

    public Call<ArrayList<LineInfo>> queryLinesByDept(String rfId) {
        return api.queryLinesByDept(rfId);
    }

    public Call<ArrayList<RecordInfo>> queryPointsInfoByLine(int lineid, String queryBegin) {
        return api.queryPointsInfoByLine(lineid, queryBegin);
    }

    public Call<Void> addRecord(String rfid, String person, String content, int errornum, String deptId) {
        return api.addRecord(rfid, person, content, errornum, deptId);
    }

    public Call<Void> addRecord2(String rfid, String person, String deptId, String json) {
        return api.addRecord2(rfid, person, deptId, json);
    }

    public Call<Void> addRecord3(String rfid, String person, String deptId, String json) {
        return api.addRecord3(rfid, person, deptId, json);
    }

    public Call<PageSerializable<TNFCPatrolPoint>> queryPoints(String rfid) {
        return api.queryPoints(rfid);
    }

    public Call<PageSerializable<TNFCPatrolPosition>> queryPositions(String rfid, int pageNum, int pageSize) {
        return api.queryPositions(rfid, pageNum, pageSize);
    }
}
