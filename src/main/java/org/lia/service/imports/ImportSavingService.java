package org.lia.service.imports;

import org.lia.dto.imports.*;
import org.lia.models.dragon.Dragon;
import org.lia.models.dragon.DragonCave;
import org.lia.models.dragon.DragonHead;
import org.lia.models.utils.Coordinates;
import org.lia.models.person.Person;
import org.lia.repository.CoordinatesRepository;
import org.lia.repository.DragonCaveRepository;
import org.lia.repository.DragonHeadRepository;
import org.lia.repository.DragonRepository;
import org.lia.repository.PersonRepository;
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

    public ImportSavingService(DragonRepository dragonRepository,
                               CoordinatesRepository coordinatesRepository,
                               DragonCaveRepository dragonCaveRepository,
                               DragonHeadRepository dragonHeadRepository,
                               PersonRepository personRepository) {
        this.dragonRepository = dragonRepository;
        this.coordinatesRepository = coordinatesRepository;
        this.dragonCaveRepository = dragonCaveRepository;
        this.dragonHeadRepository = dragonHeadRepository;
        this.personRepository = personRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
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
                    dragon.setColor(org.lia.models.utils.Color.valueOf(d.getColor()));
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

            saved.add(dragonRepository.save(dragon));
        }
        return saved.size();
    }
}

