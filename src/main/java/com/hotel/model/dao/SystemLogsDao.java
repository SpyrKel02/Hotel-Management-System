package com.hotel.model.dao;

import com.hotel.model.logs.SystemLogs;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.Transaction;

import java.util.List;

public class SystemLogsDao {

    private final SessionFactory sessionFactory;

    public SystemLogsDao(SessionFactory sessionFactory) {
        this.sessionFactory = sessionFactory;
    }

    public List<SystemLogs> getSystemLogs(){
        try(Session session = this.sessionFactory.openSession()){
            return session.createQuery("FROM SystemLogs s ORDER BY s.actionCreatedAt DESC, s.logID DESC", SystemLogs.class)
                    .list();
        }
    }
}