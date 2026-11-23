package com.ds03.driver.driver;
import java.util.*;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class DriverApplicationService {
 private final DriverRepository repo; private final RabbitTemplate rabbit; private final String exchange;
 public DriverApplicationService(DriverRepository repo,RabbitTemplate rabbit,@Value("${app.messaging.exchange}") String exchange){this.repo=repo;this.rabbit=rabbit;this.exchange=exchange;}
 @Transactional public DriverResponse create(CreateDriverRequest r,String c){if(repo.existsByUserId(r.userId()))throw new ResponseStatusException(HttpStatus.CONFLICT,"Tài xế đã tồn tại"); Driver d=repo.save(new Driver(r.userId(),r.displayName(),r.vehiclePlate(),r.latitude(),r.longitude()));return DriverResponse.from(d);}
 @Transactional(readOnly=true) public List<DriverResponse> available(){return repo.findByStatus(DriverStatus.AVAILABLE).stream().map(DriverResponse::from).toList();}
 @Transactional(readOnly=true) public DriverResponse byUserId(UUID userId){return repo.findByUserId(userId).map(DriverResponse::from).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Chưa tạo hồ sơ tài xế"));}
 @Transactional(readOnly=true) public DriverResponse byId(UUID id){return DriverResponse.from(get(id));}
 @Transactional public DriverResponse updateStatus(UUID id,DriverStatus status,String c){Driver d=get(id);if(d.getStatus()==DriverStatus.BUSY)throw new ResponseStatusException(HttpStatus.CONFLICT,"Không thể đổi trạng thái khi đang có chuyến");if(status==DriverStatus.BUSY)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Trạng thái BUSY chỉ do hệ thống đặt");d.setStatus(status);DriverResponse out=DriverResponse.from(repo.save(d));rabbit.convertAndSend(exchange,"driver.status.changed",Map.of("eventId",UUID.randomUUID().toString(),"correlationId",corr(c),"driverId",id.toString(),"status",status.name()));return out;}
 @Transactional public DriverResponse updateLocation(UUID id,LocationRequest r){Driver d=get(id);d.setLocation(r.latitude(),r.longitude());return DriverResponse.from(repo.save(d));}
 @Transactional public DriverResponse updateProfile(UUID id,UpdateDriverProfileRequest r){Driver d=get(id);d.setDisplayName(r.displayName());return DriverResponse.from(repo.save(d));}
 @Transactional public DriverResponse reserve(UUID id,String c){Driver d=get(id);if(d.getStatus()!=DriverStatus.AVAILABLE)throw new ResponseStatusException(HttpStatus.CONFLICT,"Tài xế không còn sẵn sàng");d.setStatus(DriverStatus.BUSY);DriverResponse out=DriverResponse.from(repo.saveAndFlush(d));rabbit.convertAndSend(exchange,"driver.reserved",Map.of("eventId",UUID.randomUUID().toString(),"correlationId",corr(c),"driverId",id.toString()));return out;}
 @Transactional public DriverResponse release(UUID id,String c){Driver d=get(id);if(d.getStatus()==DriverStatus.AVAILABLE)return DriverResponse.from(d);if(d.getStatus()!=DriverStatus.BUSY)throw new ResponseStatusException(HttpStatus.CONFLICT,"Tài xế không ở trạng thái đang bận");d.setStatus(DriverStatus.AVAILABLE);DriverResponse out=DriverResponse.from(repo.saveAndFlush(d));rabbit.convertAndSend(exchange,"driver.released",Map.of("eventId",UUID.randomUUID().toString(),"correlationId",corr(c),"driverId",id.toString()));return out;}
 private Driver get(UUID id){return repo.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Không tìm thấy tài xế"));}
 private String corr(String c){return c==null||c.isBlank()?UUID.randomUUID().toString():c;}
}
