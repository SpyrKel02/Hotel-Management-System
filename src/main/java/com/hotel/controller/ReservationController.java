package com.hotel.controller;

import com.hotel.model.dao.ReservationDao;
import com.hotel.model.dao.RoomDao;
import com.hotel.model.tables.Customer;
import com.hotel.model.tables.Reservation;
import com.hotel.model.tables.Room;
import com.hotel.model.tables.Service;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.Transaction;

import java.math.BigDecimal;
import java.sql.Connection;
import java.time.LocalDate;
import java.util.List;

public class ReservationController {

    private final SessionFactory sessionFactory;
    private final RoomDao roomDao;

    public ReservationController(SessionFactory sessionFactory, RoomDao roomDao) {
        this.sessionFactory = sessionFactory;
        this.roomDao = roomDao;
    }

    public int makeReservation(Customer customer, Room targetRoom, LocalDate checkInDate,
                               LocalDate checkOutDate, Integer adultsCount, Integer childrenCount,
                               List<Service> selectedServices){

        Transaction transaction = null;
        try(Session session = sessionFactory.openSession()){

            // μέσω της παρακάτων εντολής εξασφαλίζουμε ότι τα δεδομένα που θα διαβάσει η συναλλαγή δεν θα αλλοιωθούν από άλλη ταυτόχρονη συναλλαγή
            session.doWork(connection -> connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ));

            transaction = session.beginTransaction();

            System.out.println("[" + customer.getEmail() + "] Προσπάθεια ανάκτησης και κλειδώματος του Δωματίου ID: " + targetRoom.getRoomId());

            Room room = roomDao.findRoomByID(session,targetRoom.getRoomId());

            if(room == null){
                System.out.println("[" + customer.getEmail() + "] Το δωμάτιο δεν βρέθηκε: ");
                transaction.rollback();
                return -1;
            }
            if(!"Available".equalsIgnoreCase(room.getStatus())){
                System.out.println("["+ customer.getEmail() + "] Το δωμάτιο "+ room.getRoomNumber()+" δεν είναι διαθέσιμο: "+room.getStatus());
                transaction.rollback();
                return -1;
            }

            //έλεγχος αν ο πελάτης έχει ήδη ενεργή κράτηση
            Long activeReservation = session.createQuery(
                    "SELECT COUNT(r) FROM Reservation r WHERE r.status = 'Confirmed' AND ("+
                            "LOWER(r.customer.email) = LOWER(:email) OR "+
                            "(LOWER(r.customer.firstName) = LOWER(:firstName) AND LOWER(r.customer.lastName) = LOWER(:lastName)) OR "+
                            "(:customerId IS NOT NULL AND r.customer.id = :customerId))",Long.class)
                    .setParameter("email",customer.getEmail().trim())
                    .setParameter("firstName",customer.getFirstName().trim())
                    .setParameter("lastName",customer.getLastName().trim())
                    .setParameter("customerId",customer.getCustomerId()).uniqueResult();
            if(activeReservation != null && activeReservation > 0){
                System.out.println("[" + customer.getEmail() + "] Αποτυχία: Ο πελάτης (" + customer.getFirstName() + " " + customer.getLastName() + ") έχει ήδη ενεργή κράτηση!");
                transaction.rollback();
                return -2;
            }

            Customer managedCustomer = session.merge(customer);

            Reservation reservation = new Reservation(managedCustomer, room, checkInDate, checkOutDate,
                    adultsCount, childrenCount,BigDecimal.ZERO,"Confirmed");

            if(selectedServices != null && !selectedServices.isEmpty()){
                reservation.setServices(selectedServices);
            }

            Reservation savedReservation = session.merge(reservation);
            session.flush();
            int newReservationId = savedReservation.getReservationId();

            session.createNativeMutationQuery("CALL calculate_reservation_total(:resId)")//μέσω της Stored Procedures γίνεται ο αυτόματος υπολογισμός του κόστους total_price
                    .setParameter("resId", newReservationId)
                    .executeUpdate();

            session.createMutationQuery("UPDATE Room r SET r.status = 'Booked' WHERE r.id = :rId")
                    .setParameter("rId", room.getRoomId())
                    .executeUpdate();

            transaction.commit();
            System.out.println("Επιτυχής κράτηση δωματίου "+room.getRoomNumber()+" στον πελάτη με email "+customer.getEmail()+" με reservation id: "+newReservationId);
            return newReservationId;
        }catch (Exception e) {
            System.out.println("Αποτυχία συναλλαγής: " + e.getMessage());
            e.printStackTrace();
            try {
                if (transaction != null && transaction.isActive()) {
                    transaction.rollback();
                }
            } catch (Exception rbEx) {
                // Αγνοούμε σφάλμα rollback αν η σύνδεση έκλεισε ήδη
                rbEx.printStackTrace();
            }
            return -1;
        }
    }

    public boolean cancelReservation(int reservationId){
        Transaction transaction = null;
        try(Session session = sessionFactory.openSession()){
            transaction = session.beginTransaction();

            Reservation reservation = session.get(Reservation.class, reservationId);
            if(reservation == null || "Cancelled".equals(reservation.getStatus())){
                transaction.rollback();
                return false;
            }

            reservation.setStatus("Cancelled");
            session.merge(reservation);

            Room room = reservation.getRoomId();
            if(room != null){
                session.createMutationQuery("UPDATE Room r SET r.status = 'Available' WHERE r.id = :rId")
                        .setParameter("rId", room.getRoomId())
                        .executeUpdate();
            }

            transaction.commit();
            return true;
        }catch(Exception e){
            System.out.println("Αποτυχία ακύρωσης: " + e.getMessage());
            e.printStackTrace();
            try {
                if(transaction != null && transaction.isActive()){
                    transaction.rollback();
                }
            } catch (Exception rbEx) {
                // Η σύνδεση είχε ήδη κλείσει
            }
            return false;
        }
    }

    public String DoubleBookingSimulation(){

        List<Room> availableRooms = roomDao.findAvailableRooms(); // λίστα με τα διαθέσιμα δωμάτια
        if(availableRooms.isEmpty()){
            return "Δεν βρέθηκαν διαθέσιμα δωμάτια"; // λήξη function σε περίπτωση που δεν βρέθηκε κανένα διαθέσιμο δωμάτιο
        }

        Room targetRoom = availableRooms.get(0); // παίρνουμε το πρώτο διαθέσιμο δωμάτιο από την λίστα

        LocalDate checkInDate = LocalDate.now().plusDays(1);
        LocalDate checkOutDate = LocalDate.now().plusDays(3);

        Customer cus1 = new Customer("Dimitris","Dimitriou","dimitrioudim@gmail.com","69809065");
        Customer cus2 = new Customer("Marios","Nikolaou","nikolaoumar@gmail.com","6988567322");

        final int[] res1 = new int[1];
        final int[] res2 = new int[1];

        Thread thread1 = new Thread(() -> {
            res1[0] = makeReservation(cus1,targetRoom,checkInDate,checkOutDate,2,0,null);
        },"Thread-Customer-1");

        Thread thread2 = new Thread(() -> {
            res2[0] = makeReservation(cus2,targetRoom,checkInDate,checkOutDate,2,0,null);
        },"Thread-Customer-2");


        // εκκίνηση και των δύο νημάτων ταυτόχρονα όπου και τα δύο ανοίγουν δικό τους Hibernate session και transaction
        //  όποιο φτάσει πρώτο στην εντολή findRoomByID (PESSIMISTIC_WRITE / SELECT ... FOR UPDATE) κλειδώνει τη γραμμή του δωματίου στη βάση
        // ενώ το δεύτερο αναγκάζεται από την PostgreSQL να περιμένει μέχρι το πρώτο να κάνει commit() ή rollback()
        thread1.start();
        thread2.start();

        try{
            thread1.join();
            thread2.join();
        }catch(InterruptedException e){
            Thread.currentThread().interrupt();
            return "Η δοκιμή διακόπηκε "+e.getMessage();
        }

        String msg1 = (res1[0] > 0) ? "Επιτυχία (Reservation ID: "+res1[0]+")" : "Απορρίφθηκε επειδή το δωμάτιο κλειδώθηκε και δεσμεύτηκε";
        String msg2 = (res2[0] > 0) ? "Επιτυχία (Reservation ID: "+res2[0]+")" : "Απορρίφθηκε επειδή το δωμάτιο κλειδώθηκε και δεσμεύτηκε";

        return "Δοκιμή Ταυτόχρονης Πρόσβασης για το Δωμάτιο #" + targetRoom.getRoomNumber() + "\n" +
                "Μηχανισμός: Isolation Level REPEATABLE_READ + PESSIMISTIC_WRITE\n\n" +
                "• Χρήστης Α (" + cus1.getEmail() + "): " + msg1 + "\n" +
                "• Χρήστης Β (" + cus2.getEmail() + "): " + msg2;
    }
}