#!/usr/bin/env bash
# Test script: 100 cat descriptions + 100 non-cat descriptions
# Run each through POST /identify-cat and report accuracy

URL="http://localhost:8080/identify-cat"

cat_correct=0
cat_total=0
non_cat_correct=0
non_cat_total=0

# Collect misclassifications for reporting
cat_false_negatives=""
non_cat_false_positives=""

test_description() {
    local desc="$1"
    local expected_cat="$2"  # "true" or "false"

    local response
    response=$(curl -s -X POST "$URL" -H "Content-Type: application/json" -d "{\"description\": \"$desc\"}")
    local is_cat
    is_cat=$(echo "$response" | python3 -c "import sys,json; print(json.load(sys.stdin)['is_cat'])" 2>/dev/null)
    local likelihood
    likelihood=$(echo "$response" | python3 -c "import sys,json; print(round(json.load(sys.stdin)['cat_likelihood'],1))" 2>/dev/null)

    if [ "$expected_cat" = "true" ]; then
        cat_total=$((cat_total + 1))
        if [ "$is_cat" = "True" ]; then
            cat_correct=$((cat_correct + 1))
        else
            cat_false_negatives="${cat_false_negatives}\n  [${likelihood}%] ${desc}"
        fi
    else
        non_cat_total=$((non_cat_total + 1))
        if [ "$is_cat" = "False" ]; then
            non_cat_correct=$((non_cat_correct + 1))
        else
            non_cat_false_positives="${non_cat_false_positives}\n  [${likelihood}%] ${desc}"
        fi
    fi
}

echo "Running 200 test descriptions through /identify-cat..."
echo ""

# =====================================================================
# 100 CAT DESCRIPTIONS
# =====================================================================

# Direct/obvious cat descriptions
test_description "My cat loves to sleep on the windowsill all day" true
test_description "She is a beautiful siamese with blue eyes" true
test_description "He is a big fluffy orange tabby who purrs constantly" true
test_description "My kitten just learned to use the litter box" true
test_description "She is a calico with patches of orange white and black" true
test_description "My persian has the softest fur I have ever felt" true
test_description "He is a maine coon and weighs about 20 pounds" true
test_description "My little kitty loves chasing laser pointers" true
test_description "She is a ragdoll and goes limp when you pick her up" true
test_description "My bengal has beautiful spotted markings" true
test_description "He is an indoor cat who loves watching birds through the window" true
test_description "My feline companion has been with me for twelve years" true
test_description "She meows loudly every morning for breakfast" true
test_description "He purrs so loud you can hear him across the room" true
test_description "My sphynx has no fur but is incredibly warm to touch" true
test_description "She loves her catnip toys more than anything" true
test_description "He uses the scratching post instead of the furniture now" true
test_description "My abyssinian is the most active pet I have ever had" true
test_description "She is a tortoiseshell with a sassy personality" true
test_description "My tomcat roams the neighborhood at night" true

# Behavior-focused cat descriptions
test_description "She kneads my blanket every night before falling asleep" true
test_description "He pounces on anything that moves across the floor" true
test_description "She grooms herself for hours and is always clean" true
test_description "He likes to climb to the top of the bookshelf and nap" true
test_description "She stalks the birds in the backyard through the glass door" true
test_description "He hisses at strangers but is sweet with family" true
test_description "She curls up on my lap whenever I sit on the couch" true
test_description "He hunts mice in the garage and brings them to the door" true
test_description "She is very aloof and only comes to you when she wants to" true
test_description "He naps for about sixteen hours a day" true
test_description "She kneads my stomach while purring every evening" true
test_description "He always lands on his feet when he jumps off things" true
test_description "She is incredibly independent and does her own thing" true
test_description "He scratches at the door when he wants to go outside" true
test_description "She brings me dead birds as presents" true
test_description "He cuddles with me at night and purrs me to sleep" true
test_description "She climbs the curtains and I cannot get her to stop" true
test_description "He is curious about everything and investigates every box" true
test_description "She is a mouser and keeps the barn free of rodents" true
test_description "He sheds so much fur that everything is covered in it" true

# Physical trait focused cat descriptions
test_description "She has the longest whiskers I have ever seen" true
test_description "His fur is incredibly soft and fluffy" true
test_description "She has sharp retractable claws" true
test_description "His tail is always twitching when he watches something" true
test_description "She has pointy ears that rotate toward sounds" true
test_description "He is small and agile and can fit through tiny spaces" true
test_description "Her paws are so cute with little pink pads" true
test_description "He has slitted eyes that glow in the dark" true
test_description "She has a beautiful gray coat that shimmers in sunlight" true
test_description "His fangs show a little when he yawns" true

# Natural/conversational descriptions
test_description "I adopted her from the shelter and she was so scared at first but now she meows at me and purrs on my lap every night" true
test_description "He is about three years old and has orange and white fur with big green eyes" true
test_description "She is a rescue and we think she might be part siamese because of her coloring and how vocal she is" true
test_description "My little guy is a black cat with golden eyes and he loves to cuddle" true
test_description "She is five months old and still very playful always pouncing on our feet" true
test_description "He has been my companion for ten years and still acts like a kitten sometimes" true
test_description "She is a senior cat now and mostly just sleeps and eats" true
test_description "My boy is a big gray tabby who follows me everywhere in the house" true
test_description "She is white with one blue eye and one green eye" true
test_description "He is a manx so he has no tail which makes him look funny" true
test_description "I got two kittens from the same litter and they play fight all day" true
test_description "She is an indoor cat and spends most of her time on the cat tree" true
test_description "He weighs fifteen pounds and the vet says he needs to go on a diet" true
test_description "My girl is a calico and she rules the house with an iron paw" true
test_description "She is a burmese and has the most beautiful brown coat" true
test_description "He is a moggy we found as a stray and he is the sweetest thing" true
test_description "My little princess has cream colored fur and loves to be brushed" true
test_description "He is a ginger boy who is obsessed with the laser pointer" true
test_description "She has a silver coat and the most elegant walk" true
test_description "My boy is a birman with gorgeous blue eyes and fluffy fur" true

# Indirect/subtle cat descriptions
test_description "She knocks everything off the counter for no reason" true
test_description "He sleeps in a cardboard box even though I bought him a fancy bed" true
test_description "She brings me a toy mouse and drops it at my feet wanting to play" true
test_description "He chases his own tail and then gets mad at it" true
test_description "She fits herself into the smallest spaces and falls asleep there" true
test_description "He chatters at the squirrels outside the window" true
test_description "She turns her nose up at expensive food but loves the cheap stuff" true
test_description "He has nine lives I swear because he has survived so many things" true
test_description "She sits on my keyboard whenever I try to work" true
test_description "He acts like he owns the place and we are just his servants" true
test_description "She rubs her face against my legs when I get home" true
test_description "He stares at the wall for no apparent reason" true
test_description "She pushed a glass off the table and just watched it fall" true
test_description "He rolls onto his back but it is a trap if you try to pet his belly" true
test_description "She zoomies around the house at 3am every single night" true
test_description "He sits in the bathroom sink and refuses to move" true
test_description "She only drinks water from the faucet not her bowl" true
test_description "He has claimed the sunny spot on the carpet as his territory" true
test_description "She does that slow blink thing that means she trusts you" true
test_description "He brings me socks from the laundry like they are prey" true

# =====================================================================
# 100 NON-CAT DESCRIPTIONS (various pets)
# =====================================================================

# Dogs
test_description "My golden retriever loves to play fetch in the park" false
test_description "He is a german shepherd and works as a police dog" false
test_description "She is a labrador and loves swimming in the lake" false
test_description "My poodle just got a new haircut at the groomer" false
test_description "He is a bulldog with the cutest wrinkly face" false
test_description "She is a border collie who herds everything including the kids" false
test_description "My beagle howls whenever he hears a siren" false
test_description "He is a husky and sheds more than any dog I know" false
test_description "She is a chihuahua and thinks she is a big dog" false
test_description "My dachshund loves to dig holes in the backyard" false
test_description "He is a rottweiler but he is the biggest baby" false
test_description "She is a dalmatian with perfect spots" false
test_description "My puppy is teething and chews on everything" false
test_description "He wags his tail so hard his whole body wiggles" false
test_description "She loves going for walks and gets excited when I grab the leash" false
test_description "My dog barks at the mailman every single day" false
test_description "He fetches the ball and brings it right back to me" false
test_description "She learned to shake hands and roll over" false
test_description "My pup goes to doggy daycare while I am at work" false
test_description "He is a rescue mutt and the best companion I have ever had" false
test_description "She loves car rides and sticks her head out the window" false
test_description "My great dane is bigger than most people" false
test_description "He plays tug of war with his rope toy for hours" false
test_description "She is a corgi with the most adorable short legs" false
test_description "My boxer drools all over everything in the house" false

# Fish
test_description "I have a beautiful betta fish with flowing red fins" false
test_description "My goldfish has been alive for five years in his tank" false
test_description "I keep tropical fish in a planted aquarium" false
test_description "My angelfish is the prettiest thing in the tank" false
test_description "I have a school of neon tetras that swim together" false
test_description "My koi pond has six large fish that come to the surface for food" false
test_description "He is a clownfish and hides in the anemone" false
test_description "My aquarium has a pleco that keeps the glass clean" false
test_description "I just set up a saltwater reef tank with coral" false
test_description "My guppies had babies and now I have fifty fish" false

# Birds
test_description "My parrot can say over thirty words and phrases" false
test_description "She is a cockatiel who sings along to music" false
test_description "My parakeet is bright green and very chatty" false
test_description "He is a macaw with beautiful blue and gold feathers" false
test_description "I have a pair of lovebirds that are always together" false
test_description "My canary sings the most beautiful song every morning" false
test_description "She is an african grey and is incredibly smart" false
test_description "My cockatoo screams when she wants attention" false
test_description "He is a finch and loves his little swing in the cage" false
test_description "My chicken lays an egg almost every day" false

# Rabbits
test_description "My bunny loves to hop around the living room" false
test_description "She is a holland lop with the floppy ears" false
test_description "My rabbit thumps his foot when he is annoyed" false
test_description "He is a lionhead rabbit with a fluffy mane" false
test_description "She binky jumps when she is happy and it is adorable" false
test_description "My bunny eats hay and fresh vegetables every day" false
test_description "He is a rex rabbit with velvety soft fur" false
test_description "My rabbit nudges my hand for pets" false
test_description "She is a mini lop and weighs about four pounds" false
test_description "My bunny digs in his litter pan and makes a mess" false

# Hamsters and small rodents
test_description "My hamster runs on his wheel all night long" false
test_description "She is a dwarf hamster and fits in the palm of my hand" false
test_description "My guinea pig squeaks when he hears the fridge open" false
test_description "He is a chinchilla with the softest fur imaginable" false
test_description "My gerbil loves to tunnel through the bedding" false
test_description "She is a rat and is surprisingly smart and trainable" false
test_description "My mouse is tiny and loves hiding in tubes" false
test_description "He is a ferret and steals everything he can find" false
test_description "My guinea pig popcorns when he is excited" false
test_description "She is a hamster who stuffs her cheeks with food" false

# Reptiles
test_description "My bearded dragon sits on my shoulder while I watch TV" false
test_description "He is a leopard gecko with a fat tail" false
test_description "My ball python is very docile and likes to be handled" false
test_description "She is a red eared slider turtle and loves basking under her lamp" false
test_description "My chameleon changes colors depending on his mood" false
test_description "He is a corn snake and eats frozen mice" false
test_description "My iguana is four feet long and lives in a huge enclosure" false
test_description "She is a crested gecko who licks her own eyeballs" false
test_description "My tortoise is twenty years old and moves slowly but surely" false
test_description "He is a blue tongue skink and is very friendly" false

# Horses and farm animals
test_description "My horse loves to gallop across the open field" false
test_description "She is a quarter horse and great for trail riding" false
test_description "My pony is gentle enough for the kids to ride" false
test_description "He is a thoroughbred and used to race" false
test_description "My goat climbs on everything in the yard" false
test_description "She is a miniature pig and is house trained" false
test_description "My donkey brays loudly when he sees me coming with food" false
test_description "He is a llama and guards the sheep flock" false
test_description "My duck follows me around the yard quacking" false
test_description "She is a potbellied pig who loves belly rubs" false

# Exotic and other pets
test_description "My hedgehog curls into a ball when startled" false
test_description "He is a sugar glider and glides from my hand to the curtain" false
test_description "My tarantula is surprisingly calm and easy to care for" false
test_description "She is an axolotl with feathery gills" false
test_description "My hermit crab just switched to a bigger shell" false
test_description "He is a tree frog and croaks at night" false
test_description "My scorpion glows under blacklight which is cool" false
test_description "She is a salamander and lives in a terrarium with moss" false
test_description "My snake is a boa constrictor and is six feet long" false
test_description "He is a pygmy goat and loves to jump on stumps" false

# =====================================================================
# RESULTS
# =====================================================================

echo "=============================================="
echo "         CAT IDENTIFIER ACCURACY REPORT       "
echo "=============================================="
echo ""
echo "CAT DESCRIPTIONS (expected is_cat=true):"
echo "  Correct: $cat_correct / $cat_total"
cat_pct=$((cat_correct * 100 / cat_total))
echo "  Accuracy: ${cat_pct}%"
echo ""
echo "NON-CAT DESCRIPTIONS (expected is_cat=false):"
echo "  Correct: $non_cat_correct / $non_cat_total"
non_cat_pct=$((non_cat_correct * 100 / non_cat_total))
echo "  Accuracy: ${non_cat_pct}%"
echo ""
total_correct=$((cat_correct + non_cat_correct))
total=$((cat_total + non_cat_total))
total_pct=$((total_correct * 100 / total))
echo "OVERALL:"
echo "  Correct: $total_correct / $total"
echo "  Accuracy: ${total_pct}%"
echo ""

if [ -n "$cat_false_negatives" ]; then
    echo "FALSE NEGATIVES (cats classified as not-cat):"
    echo -e "$cat_false_negatives"
    echo ""
fi

if [ -n "$non_cat_false_positives" ]; then
    echo "FALSE POSITIVES (non-cats classified as cat):"
    echo -e "$non_cat_false_positives"
    echo ""
fi
