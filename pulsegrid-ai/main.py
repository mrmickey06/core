from fastapi import FastAPI, File, UploadFile
from fastapi.middleware.cors import CORSMiddleware
import pytesseract
from PIL import Image
import io
import csv
import re

# --- WINDOWS SPECIFIC SETUP ---
# Point Python directly to where you installed the Tesseract engine.
pytesseract.pytesseract.tesseract_cmd = r'C:\Program Files\Tesseract-OCR\tesseract.exe'

app = FastAPI(title="PulseGrid AI Engine", description="OCR and NLP for Medical Prescriptions")

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"], 
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

# --- CSV LOADING LOGIC ---
# --- UPDATED CSV LOADING LOGIC ---
def load_medicines_from_csv(filepath="medicines.csv"):
    medicine_keywords = set()
    try:
        with open(filepath, mode='r', encoding='utf-8') as file:
            reader = csv.DictReader(file)
            for row in reader:
                # 1. Extract Brand Name
                med_name_full = row.get("Medicine Name", "")
                if med_name_full:
                    # Clean and split
                    base_name = re.sub(r'[^a-z\s]', '', med_name_full.lower()).split()
                    if base_name and len(base_name[0]) > 3: # Ignore tiny words!
                        medicine_keywords.add(base_name[0])

                # 2. Extract Chemical Composition
                composition_full = row.get("Composition", "")
                if composition_full:
                    base_comp = composition_full.split()[0].split('(')[0].lower()
                    clean_comp = re.sub(r'[^a-z]', '', base_comp)
                    if len(clean_comp) > 3: # Ignore tiny abbreviations!
                        medicine_keywords.add(clean_comp)
                        
        print(f"Successfully loaded {len(medicine_keywords)} unique, valid keywords!")
        return medicine_keywords

    except FileNotFoundError:
        print("Warning: medicines.csv not found!")
        return {"paracetamol", "amoxicillin"}
    except Exception as e:
        print(f"Error loading CSV: {e}")
        return set()

# Load the filtered dataset into memory
KNOWN_MEDICINES = load_medicines_from_csv()

# --- UPDATED EXTRACTION LOGIC ---
@app.post("/api/ai/extract-prescription")
async def extract_prescription(file: UploadFile = File(...)):
    try:
        contents = await file.read()
        image = Image.open(io.BytesIO(contents))
        
        # Run Tesseract OCR
        extracted_text = pytesseract.image_to_string(image).lower()
        
        # Clean the OCR text (remove symbols/numbers)
        clean_text = re.sub(r'[^a-z\s]', ' ', extracted_text)
        
        # Split into words BUT only keep words that are 4 letters or longer!
        words_in_prescription = set(word for word in clean_text.split() if len(word) > 3)
        
        # Match against our filtered CSV database
        found_medicines = list(KNOWN_MEDICINES.intersection(words_in_prescription))
                
        return {
            "status": "success",
            "detected_medicines": found_medicines,
            "raw_text": extracted_text 
        }
        
    except Exception as e:
        return {
            "status": "error",
            "message": str(e)
        }

@app.get("/")
def read_root():
    return {"message": "PulseGrid AI Engine is up and running with CSV Database!"}

if __name__ == "__main__":
    import uvicorn
    print("Starting PulseGrid AI Engine on http://localhost:8001")
    uvicorn.run(app, host="0.0.0.0", port=8001)