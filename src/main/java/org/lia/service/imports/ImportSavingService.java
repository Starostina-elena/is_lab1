package org.lia.service.imports;

import org.lia.dto.imports.*;
import org.lia.models.dragon.Dragon;
import org.lia.models.dragon.DragonCave;
import org.lia.models.dragon.DragonHead;
import org.lia.models.utils.Coordinates;
import org.lia.models.utils.Location;
import org.lia.models.person.Person;
import org.lia.models.utils.Color;
import org.lia.models.utils.Country;
import org.lia.repository.CoordinatesRepository;
import org.lia.repository.DragonCaveRepository;
import org.lia.repository.DragonHeadRepository;
import org.lia.repository.DragonRepository;
import org.lia.repository.PersonRepository;
import org.lia.repository.LocationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class ImportSavingService {
    private final DragonRepository dragonRepository;
    private final CoordinatesRepository coordinatesRepository;
    private final DragonCaveRepository dragonCaveRepository;
    private final DragonHeadRepository dragonHeadRepository;
    private final PersonRepository personRepository;
    private final LocationRepository locationRepository;

    public ImportSavingService(DragonRepository dragonRepository,
                               CoordinatesRepository coordinatesRepository,
                               DragonCaveRepository dragonCaveRepository,
                               DragonHeadRepository dragonHeadRepository,
                               PersonRepository personRepository,
                               LocationRepository locationRepository) {
        this.dragonRepository = dragonRepository;
        this.coordinatesRepository = coordinatesRepository;
        this.dragonCaveRepository = dragonCaveRepository;
        this.dragonHeadRepository = dragonHeadRepository;
        this.personRepository = personRepository;
        this.locationRepository = locationRepository;
    }

    @Transactional(propagation = Propagation.REQUIRED, rollbackFor = Exception.class)
    public int saveAllFromDtosTransactional(List<DragonImportDto> dtos) {
        List<Dragon> saved = new ArrayList<>();
        for (DragonImportDto d : dtos) {
            Dragon dragon = new Dragon();
            dragon.setName(d.getName());
            if (d.getAge() != null) dragon.setAge(d.getAge());

            try {
                if (d.getCreationDate() != null) {
                    dragon.setCreationDate(ZonedDateTime.parse(d.getCreationDate()));
                } else {
                    dragon.setCreationDate(ZonedDateTime.now());
                }
            } catch (DateTimeParseException ex) {
                throw new IllegalArgumentException("Invalid creationDate format: " + d.getCreationDate());
            }

            Coordinates coords = new Coordinates();
            coords.setX(d.getCoordinates().getX());
            coords.setY(d.getCoordinates().getY());
            coordinatesRepository.save(coords);
            dragon.setCoordinates(coords);

            DragonCave cave = new DragonCave();
            cave.setDepth(d.getCave().getDepth());
            dragonCaveRepository.save(cave);
            dragon.setCave(cave);

            if (d.getHead() != null) {
                DragonHead head = new DragonHead();
                head.setEyesCount(d.getHead().getEyesCount());
                dragonHeadRepository.save(head);
                dragon.setHead(head);
            }

            if (d.getKillerId() != null) {
                Optional<Person> personOpt = personRepository.findById(d.getKillerId());
                if (personOpt.isEmpty()) {
                    throw new IllegalArgumentException("Killer with id " + d.getKillerId() + " not found");
                }
                dragon.setKiller(personOpt.get());
            }

            try {
                if (d.getColor() != null) {
                    dragon.setColor(Color.valueOf(d.getColor()));
                }
                if (d.getType() != null) {
                    dragon.setType(org.lia.models.utils.DragonType.valueOf(d.getType()));
                }
                if (d.getCharacter() != null) {
                    dragon.setCharacter(org.lia.models.utils.DragonCharacter.valueOf(d.getCharacter()));
                }
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("Invalid enum value: " + ex.getMessage());
            }

            throw new RuntimeException("Simulated postgres error");

            // saved.add(dragonRepository.save(dragon));
        }
        return saved.size();
    }
//
//    @Transactional(propagation = Propagation.REQUIRES_NEW)
//    public int saveLocationsTransactional(List<LocationImportDto> dtos) {
//        List<Location> saved = new ArrayList<>();
//        for (LocationImportDto d : dtos) {
//            Location loc = new Location();
//            loc.setName(d.getName());
//            loc.setX(d.getX());
//            loc.setY(d.getY() != null ? d.getY().floatValue() : null);
//            loc.setZ(d.getZ() != null ? d.getZ().floatValue() : null);
//            saved.add(locationRepository.save(loc));
//        }
//        return saved.size();
//    }

    @Transactional(propagation = Propagation.REQUIRED, rollbackFor = Exception.class)
    public int savePersonsTransactional(List<PersonImportDto> dtos) {
        List<Person> saved = new ArrayList<>();
        for (PersonImportDto d : dtos) {
            String name = d.getName();
            if (name != null && !name.isBlank()) {
                Optional<Person> existing = personRepository.findByName(name);
                if (existing.isPresent()) {
                    throw new IllegalArgumentException("Персонаж с именем '" + name + "' уже существует");
                }
            }
            Person p = new Person();
            p.setName(d.getName());
            if (d.getWeight() != null) p.setWeight(d.getWeight());

            try {
                if (d.getEyeColor() != null) p.setEyeColor(Color.valueOf(d.getEyeColor()));
                if (d.getHairColor() != null) p.setHairColor(Color.valueOf(d.getHairColor()));
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("Invalid color enum: " + ex.getMessage());
            }

            if (d.getLocationId() != null) {
                Optional<Location> loc = locationRepository.findById(d.getLocationId());
                if (loc.isEmpty()) throw new IllegalArgumentException("Location with id " + d.getLocationId() + " not found");
                p.setLocation(loc.get());
            } else if (d.getLocation() != null) {
                LocationImportDto ld = d.getLocation();
                Location loc = new Location();
                loc.setName(ld.getName());
                loc.setX(ld.getX());
                loc.setY(ld.getY() != null ? ld.getY().floatValue() : null);
                loc.setZ(ld.getZ() != null ? ld.getZ().floatValue() : null);
                locationRepository.save(loc);
                p.setLocation(loc);
            }

            if (d.getNationality() != null) {
                try {
                    p.setNationality(Country.valueOf(d.getNationality()));
                } catch (IllegalArgumentException ex) {
                    throw new IllegalArgumentException("Invalid country enum: " + ex.getMessage());
                }
            }

            saved.add(personRepository.save(p));
        }
        return saved.size();
    }
}
