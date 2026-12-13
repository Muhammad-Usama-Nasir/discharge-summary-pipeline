package com.clintech.demo.Database;

import jakarta.persistence.*;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class DBOperations {

    @Autowired
    private EntityManagerFactory emFactory;

    public Object persistEntity(Object object) {
        EntityManager manager = emFactory.createEntityManager();
        EntityTransaction transaction = manager.getTransaction();
        transaction.begin();
        try {
            manager.persist(object);
            manager.flush();
            object = manager.merge(object);
            transaction.commit();
            return object;
        } catch (Exception e) {
            if (transaction.isActive()) {
                transaction.rollback();
            }
            throw new RuntimeException(" *** fnc Save Entity Error ***: " + object, e);
        } finally {
            manager.close();
        }
    }

    @SuppressWarnings("unchecked")
    public <T> List<T> StoredProcedureQuery(String proc_name, Class<T> resultClass,
            List<StoredProcedureParameters> lstparams) {
        EntityManager manager = emFactory.createEntityManager();
        List<T> result = null;
        String sp = " *** Procedure: *** " + proc_name;
        try {
            StoredProcedureQuery proc = manager.createStoredProcedureQuery(proc_name, resultClass);
            if (lstparams != null && lstparams.size() > 0) {
                for (int i = 0; i < lstparams.size(); i++) {
                    StoredProcedureParameters param = lstparams.get(i);
                    proc.registerStoredProcedureParameter(param.paramName(), param.paramType(), param.parameterMode());
                    proc.setParameter(param.paramName(), param.paramValue());
                    sp += " '" + param.paramValue().toString() + "',";
                }
            }
            System.out.println(sp);
            proc.execute();
            result = proc.getResultList();
            return result;
        } catch (NoResultException nre) {
            System.err.println("No results returned for stored procedure: " + proc_name);
            return null;
        } catch (Exception e) {
            System.err.println("Exception occurred while executing stored procedure: " + proc_name);
            e.printStackTrace();
            throw new RuntimeException("Error executing stored procedure: " + proc_name, e);
        } finally {
            if (manager != null && manager.isOpen()) {
                manager.close();
            }
        }
    }

}
