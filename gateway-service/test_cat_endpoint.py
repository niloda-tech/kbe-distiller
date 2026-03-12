#!/usr/bin/env python3
"""Test 100 cat descriptions and 100 non-cat descriptions against /identify-cat."""

import json
import urllib.request

URL = "http://localhost:8080/identify-cat"

CAT_DESCRIPTIONS = [
    # Direct/obvious cat descriptions (1-20)
    "My cat loves to sleep on the windowsill all day",
    "She is a beautiful siamese with blue eyes",
    "He is a big fluffy orange tabby who purrs constantly",
    "My kitten just learned to use the litter box",
    "She is a calico with patches of orange white and black",
    "My persian has the softest fur I have ever felt",
    "He is a maine coon and weighs about 20 pounds",
    "My little kitty loves chasing laser pointers",
    "She is a ragdoll and goes limp when you pick her up",
    "My bengal has beautiful spotted markings",
    "He is an indoor cat who loves watching birds through the window",
    "My feline companion has been with me for twelve years",
    "She meows loudly every morning for breakfast",
    "He purrs so loud you can hear him across the room",
    "My sphynx has no fur but is incredibly warm to touch",
    "She loves her catnip toys more than anything",
    "He uses the scratching post instead of the furniture now",
    "My abyssinian is the most active pet I have ever had",
    "She is a tortoiseshell with a sassy personality",
    "My tomcat roams the neighborhood at night",
    # Behavior-focused (21-40)
    "She kneads my blanket every night before falling asleep",
    "He pounces on anything that moves across the floor",
    "She grooms herself for hours and is always clean",
    "He likes to climb to the top of the bookshelf and nap",
    "She stalks the birds in the backyard through the glass door",
    "He hisses at strangers but is sweet with family",
    "She curls up on my lap whenever I sit on the couch",
    "He hunts mice in the garage and brings them to the door",
    "She is very aloof and only comes to you when she wants to",
    "He naps for about sixteen hours a day",
    "She kneads my stomach while purring every evening",
    "He always lands on his feet when he jumps off things",
    "She is incredibly independent and does her own thing",
    "He scratches at the door when he wants to go outside",
    "She brings me dead birds as presents",
    "He cuddles with me at night and purrs me to sleep",
    "She climbs the curtains and I cannot get her to stop",
    "He is curious about everything and investigates every box",
    "She is a mouser and keeps the barn free of rodents",
    "He sheds so much fur that everything is covered in it",
    # Physical trait focused (41-50)
    "She has the longest whiskers I have ever seen",
    "His fur is incredibly soft and fluffy",
    "She has sharp retractable claws",
    "His tail is always twitching when he watches something",
    "She has pointy ears that rotate toward sounds",
    "He is small and agile and can fit through tiny spaces",
    "Her paws are so cute with little pink pads",
    "He has slitted eyes that glow in the dark",
    "She has a beautiful gray coat that shimmers in sunlight",
    "His fangs show a little when he yawns",
    # Natural/conversational (51-70)
    "I adopted her from the shelter and she was so scared at first but now she meows at me and purrs on my lap every night",
    "He is about three years old and has orange and white fur with big green eyes",
    "She is a rescue and we think she might be part siamese because of her coloring and how vocal she is",
    "My little guy is a black cat with golden eyes and he loves to cuddle",
    "She is five months old and still very playful always pouncing on our feet",
    "He has been my companion for ten years and still acts like a kitten sometimes",
    "She is a senior cat now and mostly just sleeps and eats",
    "My boy is a big gray tabby who follows me everywhere in the house",
    "She is white with one blue eye and one green eye",
    "He is a manx so he has no tail which makes him look funny",
    "I got two kittens from the same litter and they play fight all day",
    "She is an indoor cat and spends most of her time on the cat tree",
    "He weighs fifteen pounds and the vet says he needs to go on a diet",
    "My girl is a calico and she rules the house with an iron paw",
    "She is a burmese and has the most beautiful brown coat",
    "He is a moggy we found as a stray and he is the sweetest thing",
    "My little princess has cream colored fur and loves to be brushed",
    "He is a ginger boy who is obsessed with the laser pointer",
    "She has a silver coat and the most elegant walk",
    "My boy is a birman with gorgeous blue eyes and fluffy fur",
    # Indirect/subtle (71-100)
    "She knocks everything off the counter for no reason",
    "He sleeps in a cardboard box even though I bought him a fancy bed",
    "She brings me a toy mouse and drops it at my feet wanting to play",
    "He chases his own tail and then gets mad at it",
    "She fits herself into the smallest spaces and falls asleep there",
    "He chatters at the squirrels outside the window",
    "She turns her nose up at expensive food but loves the cheap stuff",
    "He has nine lives I swear because he has survived so many things",
    "She sits on my keyboard whenever I try to work",
    "He acts like he owns the place and we are just his servants",
    "She rubs her face against my legs when I get home",
    "He stares at the wall for no apparent reason",
    "She pushed a glass off the table and just watched it fall",
    "He rolls onto his back but it is a trap if you try to pet his belly",
    "She zoomies around the house at 3am every single night",
    "He sits in the bathroom sink and refuses to move",
    "She only drinks water from the faucet not her bowl",
    "He has claimed the sunny spot on the carpet as his territory",
    "She does that slow blink thing that means she trusts you",
    "He brings me socks from the laundry like they are prey",
    "My fluffy girl loves to bat at dangling strings",
    "He chases red dots across the floor like his life depends on it",
    "She sleeps curled up in a perfect circle on my pillow",
    "He got into the Christmas tree again and knocked off all the ornaments",
    "She makes biscuits on my stomach every single morning",
    "He hides under the bed when guests come over",
    "She chirps at the birds she sees through the window",
    "He refuses to eat anything but one specific brand of wet food",
    "She wedges herself into the tiniest box and looks so pleased",
    "He headbutts me when he wants attention and will not stop until I pet him",
]

NON_CAT_DESCRIPTIONS = [
    # Dogs (1-25)
    "My golden retriever loves to play fetch in the park",
    "He is a german shepherd and works as a police dog",
    "She is a labrador and loves swimming in the lake",
    "My poodle just got a new haircut at the groomer",
    "He is a bulldog with the cutest wrinkly face",
    "She is a border collie who herds everything including the kids",
    "My beagle howls whenever he hears a siren",
    "He is a husky and sheds more than any dog I know",
    "She is a chihuahua and thinks she is a big dog",
    "My dachshund loves to dig holes in the backyard",
    "He is a rottweiler but he is the biggest baby",
    "She is a dalmatian with perfect spots",
    "My puppy is teething and chews on everything",
    "He wags his tail so hard his whole body wiggles",
    "She loves going for walks and gets excited when I grab the leash",
    "My dog barks at the mailman every single day",
    "He fetches the ball and brings it right back to me",
    "She learned to shake hands and roll over",
    "My pup goes to doggy daycare while I am at work",
    "He is a rescue mutt and the best companion I have ever had",
    "She loves car rides and sticks her head out the window",
    "My great dane is bigger than most people",
    "He plays tug of war with his rope toy for hours",
    "She is a corgi with the most adorable short legs",
    "My boxer drools all over everything in the house",
    # Fish (26-35)
    "I have a beautiful betta fish with flowing red fins",
    "My goldfish has been alive for five years in his tank",
    "I keep tropical fish in a planted aquarium",
    "My angelfish is the prettiest thing in the tank",
    "I have a school of neon tetras that swim together",
    "My koi pond has six large fish that come to the surface for food",
    "He is a clownfish and hides in the anemone",
    "My aquarium has a pleco that keeps the glass clean",
    "I just set up a saltwater reef tank with coral",
    "My guppies had babies and now I have fifty fish",
    # Birds (36-45)
    "My parrot can say over thirty words and phrases",
    "She is a cockatiel who sings along to music",
    "My parakeet is bright green and very chatty",
    "He is a macaw with beautiful blue and gold feathers",
    "I have a pair of lovebirds that are always together",
    "My canary sings the most beautiful song every morning",
    "She is an african grey and is incredibly smart",
    "My cockatoo screams when she wants attention",
    "He is a finch and loves his little swing in the cage",
    "My chicken lays an egg almost every day",
    # Rabbits (46-55)
    "My bunny loves to hop around the living room",
    "She is a holland lop with the floppy ears",
    "My rabbit thumps his foot when he is annoyed",
    "He is a lionhead rabbit with a fluffy mane",
    "She binky jumps when she is happy and it is adorable",
    "My bunny eats hay and fresh vegetables every day",
    "He is a rex rabbit with velvety soft fur",
    "My rabbit nudges my hand for pets",
    "She is a mini lop and weighs about four pounds",
    "My bunny digs in his litter pan and makes a mess",
    # Hamsters and small rodents (56-65)
    "My hamster runs on his wheel all night long",
    "She is a dwarf hamster and fits in the palm of my hand",
    "My guinea pig squeaks when he hears the fridge open",
    "He is a chinchilla with the softest fur imaginable",
    "My gerbil loves to tunnel through the bedding",
    "She is a rat and is surprisingly smart and trainable",
    "My mouse is tiny and loves hiding in tubes",
    "He is a ferret and steals everything he can find",
    "My guinea pig popcorns when he is excited",
    "She is a hamster who stuffs her cheeks with food",
    # Reptiles (66-75)
    "My bearded dragon sits on my shoulder while I watch TV",
    "He is a leopard gecko with a fat tail",
    "My ball python is very docile and likes to be handled",
    "She is a red eared slider turtle and loves basking under her lamp",
    "My chameleon changes colors depending on his mood",
    "He is a corn snake and eats frozen mice",
    "My iguana is four feet long and lives in a huge enclosure",
    "She is a crested gecko who licks her own eyeballs",
    "My tortoise is twenty years old and moves slowly but surely",
    "He is a blue tongue skink and is very friendly",
    # Horses and farm animals (76-85)
    "My horse loves to gallop across the open field",
    "She is a quarter horse and great for trail riding",
    "My pony is gentle enough for the kids to ride",
    "He is a thoroughbred and used to race",
    "My goat climbs on everything in the yard",
    "She is a miniature pig and is house trained",
    "My donkey brays loudly when he sees me coming with food",
    "He is a llama and guards the sheep flock",
    "My duck follows me around the yard quacking",
    "She is a potbellied pig who loves belly rubs",
    # Exotic pets (86-100)
    "My hedgehog curls into a ball when startled",
    "He is a sugar glider and glides from my hand to the curtain",
    "My tarantula is surprisingly calm and easy to care for",
    "She is an axolotl with feathery gills",
    "My hermit crab just switched to a bigger shell",
    "He is a tree frog and croaks at night",
    "My scorpion glows under blacklight which is cool",
    "She is a salamander and lives in a terrarium with moss",
    "My snake is a boa constrictor and is six feet long",
    "He is a pygmy goat and loves to jump on stumps",
    "My pet dove coos softly in the morning",
    "She is a pot belly pig and very affectionate",
    "My hermit crab carries his shell everywhere so cute",
    "He is a leopard tortoise and eats dandelions from the yard",
    "My pet rabbit is litter trained and roams the apartment freely",
]

assert len(CAT_DESCRIPTIONS) == 100, f"Expected 100 cat descriptions, got {len(CAT_DESCRIPTIONS)}"
assert len(NON_CAT_DESCRIPTIONS) == 100, f"Expected 100 non-cat descriptions, got {len(NON_CAT_DESCRIPTIONS)}"


def call_endpoint(description: str) -> dict:
    data = json.dumps({"description": description}).encode("utf-8")
    req = urllib.request.Request(URL, data=data, headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(req) as resp:
        return json.loads(resp.read())


def run_tests():
    cat_results = []
    non_cat_results = []

    print("Testing 100 cat descriptions...")
    for i, desc in enumerate(CAT_DESCRIPTIONS, 1):
        r = call_endpoint(desc)
        cat_results.append((desc, r))
        if i % 25 == 0:
            print(f"  ...{i}/100")

    print("Testing 100 non-cat descriptions...")
    for i, desc in enumerate(NON_CAT_DESCRIPTIONS, 1):
        r = call_endpoint(desc)
        non_cat_results.append((desc, r))
        if i % 25 == 0:
            print(f"  ...{i}/100")

    # Analyze results
    cat_tp = [(d, r) for d, r in cat_results if r["is_cat"]]
    cat_fn = [(d, r) for d, r in cat_results if not r["is_cat"]]
    non_cat_tn = [(d, r) for d, r in non_cat_results if not r["is_cat"]]
    non_cat_fp = [(d, r) for d, r in non_cat_results if r["is_cat"]]

    cat_acc = len(cat_tp) / len(cat_results) * 100
    non_cat_acc = len(non_cat_tn) / len(non_cat_results) * 100
    overall_acc = (len(cat_tp) + len(non_cat_tn)) / (len(cat_results) + len(non_cat_results)) * 100

    print()
    print("=" * 60)
    print("         CAT IDENTIFIER ACCURACY REPORT")
    print("=" * 60)
    print()
    print(f"CAT DESCRIPTIONS (expected is_cat=true):  {len(cat_tp)}/100 correct  ({cat_acc:.0f}%)")
    print(f"NON-CAT DESCRIPTIONS (expected is_cat=false): {len(non_cat_tn)}/100 correct  ({non_cat_acc:.0f}%)")
    print(f"OVERALL: {len(cat_tp)+len(non_cat_tn)}/200 correct  ({overall_acc:.1f}%)")
    print()

    # Likelihood distribution
    cat_likelihoods = [r["cat_likelihood"] for _, r in cat_results]
    non_cat_likelihoods = [r["cat_likelihood"] for _, r in non_cat_results]
    print(f"Cat description likelihood:     min={min(cat_likelihoods):.1f}  avg={sum(cat_likelihoods)/len(cat_likelihoods):.1f}  max={max(cat_likelihoods):.1f}")
    print(f"Non-cat description likelihood: min={min(non_cat_likelihoods):.1f}  avg={sum(non_cat_likelihoods)/len(non_cat_likelihoods):.1f}  max={max(non_cat_likelihoods):.1f}")
    print()

    if cat_fn:
        print(f"FALSE NEGATIVES ({len(cat_fn)} cats misclassified as not-cat):")
        for desc, r in cat_fn:
            scores = r["scores"]
            print(f"  [{r['cat_likelihood']:5.1f}%] feline={scores['feline_keywords']:.0f} behav={scores['behavior_score']:.0f} phys={scores['physical_score']:.0f} | {desc[:80]}")
        print()

    if non_cat_fp:
        print(f"FALSE POSITIVES ({len(non_cat_fp)} non-cats misclassified as cat):")
        for desc, r in non_cat_fp:
            scores = r["scores"]
            print(f"  [{r['cat_likelihood']:5.1f}%] feline={scores['feline_keywords']:.0f} behav={scores['behavior_score']:.0f} phys={scores['physical_score']:.0f} | {desc[:80]}")
        print()

    # Breed/color/age extraction stats for cat descriptions
    breeds = [r.get("breed") for _, r in cat_results if r.get("breed")]
    colors = [r.get("color") for _, r in cat_results if r.get("color")]
    ages = [r.get("age") for _, r in cat_results if r.get("age")]
    print(f"Extraction stats (cat descriptions only):")
    print(f"  Breed detected: {len(breeds)}/100")
    print(f"  Color detected: {len(colors)}/100")
    print(f"  Age detected:   {len(ages)}/100")


if __name__ == "__main__":
    run_tests()
