package com.railconnect.train_catalog_service.allocation.repository;

import com.railconnect.train_catalog_service.allocation.entity.SeatSegmentOccupancyEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Seat segment occupancy access.
 *
 * <p>There is deliberately no pessimistic lock here. Seats are claimed with a
 * compare-and-set on the {@code version} column, which is what makes the "first to pay wins"
 * rule work without holding a database lock (or a seat) for anyone:
 *
 * <ol>
 *   <li>read the row and its {@code version},</li>
 *   <li>compute the segments that are still free,</li>
 *   <li>{@link #claimSegments} — the write only lands if the version is unchanged.</li>
 * </ol>
 *
 * <p>Two concurrent buyers can both read version {@code n}; exactly one UPDATE affects a row, and
 * the loser is told the seat is gone instead of silently overwriting the winner.
 */
@Repository
public interface SeatSegmentOccupancyRepository extends JpaRepository<SeatSegmentOccupancyEntity, String> {

    List<SeatSegmentOccupancyEntity> findByTrainOperationId(String trainOperationId);

    List<SeatSegmentOccupancyEntity> findByTrainOperationIdAndTravelClass(String trainOperationId, String travelClass);

    List<SeatSegmentOccupancyEntity> findByTrainIdAndTravelDate(String trainId, LocalDate travelDate);

    Optional<SeatSegmentOccupancyEntity> findByTrainOperationIdAndCoachNumberAndSeatNumber(
        String trainOperationId, String coachNumber, int seatNumber
    );

    /**
     * Compare-and-set claim of a seat's segments.
     *
     * <p>Updates the occupancy bitmap only when {@code version} still matches what the caller read
     * and the segments it is claiming are still unoccupied. The {@code WHERE} clause re-tests the
     * bitmap inside the database, so a stale read cannot slip a duplicate booking through.
     *
     * @return 1 when this caller won the seat, 0 when another transaction got there first.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE seat_segment_occupancies
               SET occupied_segments_bitmap = :bitmap,
                   version = version + 1,
                   updated_at = :updatedAt
             WHERE id = :id
               AND version = :expectedVersion
               AND (occupied_segments_bitmap & :claimedMask) = :zeroMask
            """, nativeQuery = true)
    int claimSegments(@Param("id") String id,
                      @Param("expectedVersion") long expectedVersion,
                      @Param("bitmap") byte[] bitmap,
                      @Param("claimedMask") byte[] claimedMask,
                      @Param("zeroMask") byte[] zeroMask,
                      @Param("updatedAt") java.time.Instant updatedAt);

    /**
     * Compare-and-set release of a seat's segments, used by cancellation and refund paths.
     *
     * @return 1 when the release was applied, 0 when the row changed underneath us.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE seat_segment_occupancies
               SET occupied_segments_bitmap = :bitmap,
                   version = version + 1,
                   updated_at = :updatedAt
             WHERE id = :id
               AND version = :expectedVersion
            """, nativeQuery = true)
    int releaseSegments(@Param("id") String id,
                        @Param("expectedVersion") long expectedVersion,
                        @Param("bitmap") byte[] bitmap,
                        @Param("updatedAt") java.time.Instant updatedAt);
}
