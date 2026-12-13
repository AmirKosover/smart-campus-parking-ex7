package il.ac.braude.parking.server.persistence;

import il.ac.braude.parking.common.ParkingSpotDTO;
import il.ac.braude.parking.server.ParkingSpotRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityTransaction;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.RollbackException;
import jakarta.persistence.TypedQuery;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

public class JpaParkingSpotRepository implements ParkingSpotRepository {

    @Override
    public List<ParkingSpotDTO> findByZone(String zoneName) throws SQLException {
        try (EntityManager em = JpaUtil.createEntityManager()) {
            TypedQuery<ParkingSpotEntity> query = em.createQuery(
                    "SELECT p FROM ParkingSpotEntity p WHERE p.zoneName = :zone ORDER BY p.spotId",
                    ParkingSpotEntity.class);
            query.setParameter("zone", zoneName);
            return query.getResultList().stream()
                    .map(ParkingSpotEntity::toDto)
                    .toList();
        } catch (Exception e) {
            throw new SQLException("Failed to query parking spots by zone: " + zoneName, e);
        }
    }

    @Override
    public Optional<ParkingSpotDTO> findById(String spotId) throws SQLException {
        try (EntityManager em = JpaUtil.createEntityManager()) {
            ParkingSpotEntity entity = em.find(ParkingSpotEntity.class, spotId);
            return Optional.ofNullable(entity).map(ParkingSpotEntity::toDto);
        } catch (Exception e) {
            throw new SQLException("Failed to find parking spot by id: " + spotId, e);
        }
    }

    @Override
    public Optional<ParkingSpotDTO> reserveSpot(String spotId, String studentId, int expectedVersion) throws SQLException {
        try (EntityManager em = JpaUtil.createEntityManager()) {
            EntityTransaction tx = em.getTransaction();
            try {
                tx.begin();
                ParkingSpotEntity entity = em.find(ParkingSpotEntity.class, spotId);
                if (entity == null || !entity.isAvailable() || entity.getVersion() != expectedVersion) {
                    tx.rollback();
                    return Optional.empty();
                }
                entity.setStatus("RESERVED");
                entity.setReservedBy(studentId);
                tx.commit();
                return Optional.of(entity.toDto());
            } catch (OptimisticLockException | RollbackException e) {
                if (tx.isActive()) {
                    tx.rollback();
                }
                return Optional.empty();
            } catch (Exception e) {
                if (tx.isActive()) {
                    tx.rollback();
                }
                throw new SQLException("Failed to reserve spot: " + spotId, e);
            }
        }
    }

    @Override
    public Optional<ParkingSpotDTO> releaseSpot(String spotId, String studentId) throws SQLException {
        try (EntityManager em = JpaUtil.createEntityManager()) {
            EntityTransaction tx = em.getTransaction();
            try {
                tx.begin();
                ParkingSpotEntity entity = em.find(ParkingSpotEntity.class, spotId);
                if (entity == null || !"RESERVED".equalsIgnoreCase(entity.getStatus())
                        || studentId == null || !studentId.equals(entity.getReservedBy())) {
                    tx.rollback();
                    return Optional.empty();
                }
                entity.setStatus("AVAILABLE");
                entity.setReservedBy(null);
                tx.commit();
                return Optional.of(entity.toDto());
            } catch (OptimisticLockException | RollbackException e) {
                if (tx.isActive()) {
                    tx.rollback();
                }
                return Optional.empty();
            } catch (Exception e) {
                if (tx.isActive()) {
                    tx.rollback();
                }
                throw new SQLException("Failed to release spot: " + spotId, e);
            }
        }
    }

    @Override
    public void resetAllSpotsForTesting() throws SQLException {
        try (EntityManager em = JpaUtil.createEntityManager()) {
            EntityTransaction tx = em.getTransaction();
            try {
                tx.begin();
                em.createQuery("UPDATE ParkingSpotEntity p SET p.status = 'AVAILABLE', p.reservedBy = NULL, p.version = 1")
                        .executeUpdate();
                tx.commit();
            } catch (Exception e) {
                if (tx.isActive()) {
                    tx.rollback();
                }
                throw new SQLException("Failed to reset all spots for testing", e);
            }
        }
    }
}