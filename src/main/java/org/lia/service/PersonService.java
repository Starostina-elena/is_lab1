package org.lia.service;


import org.lia.models.person.Person;
import org.lia.repository.PersonRepository;
import org.lia.cache.RemoteCacheService;

import org.springframework.data.domain.Example;
import org.springframework.data.domain.ExampleMatcher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Optional;

@Service
public class PersonService {
    private static final Logger log = LoggerFactory.getLogger(PersonService.class);
    private final PersonRepository personRepository;
    private final NotificationService notificationService;
    private final RemoteCacheService remoteCacheService;

    public PersonService(PersonRepository personRepository, NotificationService notificationService, RemoteCacheService remoteCacheService) {
        this.personRepository = personRepository;
        this.notificationService = notificationService;
        this.remoteCacheService = remoteCacheService;
    }

    public Person savePerson(Person person) {
        String name = person.getName();
        if (name != null && !name.isBlank()) {
            Optional<Person> existing = personRepository.findByName(name);
            if (existing.isPresent()) {
                Person found = existing.get();
                if (person.getId() == null || !found.getId().equals(person.getId())) {
                    throw new IllegalArgumentException("Персонаж с именем '" + name + "' уже существует");
                }
            }
        }

        Person saved = personRepository.saveAndFlush(person);
        log.debug("Person saved with id={}", saved.getId());
        try {
            String region = saved.getClass().getName();
            String key = String.valueOf(saved.getId());
            log.debug("PersonService: writing to region cache '{}' key={}", region, key);
            remoteCacheService.putEntity(region, key, saved); // region cache (FQN)
            log.debug("PersonService: writing to configured cache (fallback) key={}", key);
            //remoteCacheService.putEntity(null, key, saved);   // configured global cache (fallback)
        } catch (Throwable t) {
            log.error("Failed to write Person id={} to remote cache: {}", saved.getId(), t.getMessage(), t);
        }
        notificationService.sendReload("persons");
        return saved;
    }

    public long count() {
        return personRepository.count();
    }

    public Person findById(Long id) {
        return personRepository.findById(id).orElse(null);
    }

    public void deleteById(Long id) {
        personRepository.deleteById(id);
        notificationService.sendReload("persons");
    }

    public Iterable<Person> findAll() {
        return personRepository.findAll();
    }

    public Iterable<Person> findByLocationId(Long locationId) {
        return personRepository.findByLocationId(locationId);
    }

    public Page<Person> getPersonsPagedAndFiltered(Pageable pageable, String filter) {
        if (filter == null || filter.isEmpty()) {
            return personRepository.findAll(pageable);
        }
        Person probe = new Person();
        probe.setName(filter);
        ExampleMatcher matcher = ExampleMatcher.matching()
                .withIgnoreCase()
                .withStringMatcher(ExampleMatcher.StringMatcher.CONTAINING);
        Example<Person> example = Example.of(probe, matcher);
        return personRepository.findAll(example, pageable);
    }

    public long countFiltered(String filter) {
        if (filter == null || filter.isEmpty()) {
            return personRepository.count();
        }
        Person probe = new Person();
        probe.setName(filter);
        ExampleMatcher matcher = ExampleMatcher.matching()
                .withIgnoreCase()
                .withStringMatcher(ExampleMatcher.StringMatcher.CONTAINING);
        Example<Person> example = Example.of(probe, matcher);
        return personRepository.count(example);
    }

    public Iterable<Person> findPersonsByNameSubstring(String search) {
        return personRepository.findPersonsByNameSubstring(search);
    }

    public void updatePersonsLocation(List<Long> personIds, long locationId) {
        personRepository.updatePersonsLocation(personIds, locationId);
        notificationService.sendReload("persons");
    }
}
